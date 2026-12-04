package hub

import (
	"errors"
	"sync"
	"time"

	"github.com/gorilla/websocket"
)

const (
	defaultWriteWait     = 5 * time.Second
	defaultSendQueueSize = 64
)

var errConnClosed = errors.New("connection closed")

type outMessage struct {
	payload    interface{}
	closeAfter bool
}

// SafeConn wraps *websocket.Conn with a bounded outbound queue and single writer
// goroutine so slow or stalled clients drop cleanly without blocking peers or party locks.
type SafeConn struct {
	mu        sync.Mutex
	conn      *websocket.Conn
	send      chan outMessage
	closed    bool
	closeOnce sync.Once
	writeWait time.Duration
}

func NewSafeConn(conn *websocket.Conn) *SafeConn {
	return newSafeConnWithConfig(conn, defaultWriteWait, defaultSendQueueSize)
}

func newSafeConnWithConfig(conn *websocket.Conn, writeWait time.Duration, queueSize int) *SafeConn {
	if writeWait <= 0 {
		writeWait = defaultWriteWait
	}
	if queueSize <= 0 {
		queueSize = defaultSendQueueSize
	}
	sc := &SafeConn{
		conn:      conn,
		send:      make(chan outMessage, queueSize),
		writeWait: writeWait,
	}
	go sc.writeLoop()
	return sc
}

func (s *SafeConn) writeLoop() {
	for msg := range s.send {
		if s.conn == nil {
			if msg.closeAfter {
				_ = s.Close()
				return
			}
			continue
		}
		_ = s.conn.SetWriteDeadline(time.Now().Add(s.writeWait))
		if err := s.conn.WriteJSON(msg.payload); err != nil || msg.closeAfter {
			_ = s.Close()
			return
		}
	}
}

func (s *SafeConn) enqueue(msg outMessage) error {
	s.mu.Lock()
	if s.closed {
		s.mu.Unlock()
		return errConnClosed
	}
	select {
	case s.send <- msg:
		s.mu.Unlock()
		return nil
	default:
		// Outbound buffer is full: client is stalled. Close outside lock to drop it cleanly.
		s.closed = true
		close(s.send)
		s.mu.Unlock()
		s.closeUnderlying()
		return errConnClosed
	}
}

func (s *SafeConn) WriteJSON(v interface{}) error {
	return s.enqueue(outMessage{payload: v})
}

func (s *SafeConn) SendAndClose(v interface{}) error {
	return s.enqueue(outMessage{payload: v, closeAfter: true})
}

func (s *SafeConn) closeUnderlying() {
	s.closeOnce.Do(func() {
		if s.conn != nil {
			_ = s.conn.Close()
		}
	})
}

func (s *SafeConn) Close() error {
	s.mu.Lock()
	if !s.closed {
		s.closed = true
		close(s.send)
	}
	s.mu.Unlock()
	s.closeUnderlying()
	return nil
}

// Hub coordinates active WebSocket connections across rooms.
type Hub struct {
	mu      sync.RWMutex
	sockets map[string]map[string]*SafeConn // code -> memberId -> SafeConn
}

func NewHub() *Hub {
	return &Hub{
		sockets: make(map[string]map[string]*SafeConn),
	}
}

func (h *Hub) Attach(code, memberId string, conn *websocket.Conn) *SafeConn {
	sc := NewSafeConn(conn)
	h.mu.Lock()
	room, ok := h.sockets[code]
	if !ok {
		room = make(map[string]*SafeConn)
		h.sockets[code] = room
	}
	prev := room[memberId]
	room[memberId] = sc
	h.mu.Unlock()

	// Close previous connection outside lock so it doesn't stall other parties
	if prev != nil && prev != sc {
		_ = prev.Close()
	}
	return sc
}

func (h *Hub) Detach(code, memberId string, sc *SafeConn) {
	h.mu.Lock()
	defer h.mu.Unlock()

	room, ok := h.sockets[code]
	if !ok {
		return
	}
	if room[memberId] == sc {
		delete(room, memberId)
	}
	if len(room) == 0 {
		delete(h.sockets, code)
	}
}

func (h *Hub) DropParty(code string) {
	h.mu.Lock()
	room := h.sockets[code]
	delete(h.sockets, code)
	h.mu.Unlock()

	if room != nil {
		for _, sc := range room {
			_ = sc.Close()
		}
	}
}

func (h *Hub) MembersOnline(code string) []string {
	h.mu.RLock()
	defer h.mu.RUnlock()

	room := h.sockets[code]
	if room == nil {
		return nil
	}
	members := make([]string, 0, len(room))
	for mid := range room {
		members = append(members, mid)
	}
	return members
}

func (h *Hub) ActiveCodes() []string {
	h.mu.RLock()
	defer h.mu.RUnlock()

	codes := make([]string, 0, len(h.sockets))
	for c := range h.sockets {
		codes = append(codes, c)
	}
	return codes
}

func (h *Hub) Send(code, memberId string, payload interface{}) {
	h.mu.RLock()
	room := h.sockets[code]
	var target *SafeConn
	if room != nil {
		target = room[memberId]
	}
	h.mu.RUnlock()

	if target != nil {
		if err := target.WriteJSON(payload); err != nil {
			h.Detach(code, memberId, target)
		}
	}
}

func (h *Hub) SendAndClose(code, memberId string, payload interface{}) {
	h.mu.Lock()
	room := h.sockets[code]
	var target *SafeConn
	if room != nil {
		target = room[memberId]
		if target != nil {
			delete(room, memberId)
			if len(room) == 0 {
				delete(h.sockets, code)
			}
		}
	}
	h.mu.Unlock()

	if target != nil {
		_ = target.SendAndClose(payload)
	}
}

func (h *Hub) CloseMember(code, memberId string) {
	h.mu.RLock()
	room := h.sockets[code]
	var target *SafeConn
	if room != nil {
		target = room[memberId]
	}
	h.mu.RUnlock()
	if target != nil {
		_ = target.Close()
	}
}

func (h *Hub) Broadcast(code string, payload interface{}, skipMemberId string) {
	h.mu.RLock()
	room := h.sockets[code]
	if len(room) == 0 {
		h.mu.RUnlock()
		return
	}
	type target struct {
		memberId string
		sc       *SafeConn
	}
	targets := make([]target, 0, len(room))
	for mid, sc := range room {
		if mid != skipMemberId {
			targets = append(targets, target{memberId: mid, sc: sc})
		}
	}
	h.mu.RUnlock()

	for _, t := range targets {
		if err := t.sc.WriteJSON(payload); err != nil {
			h.Detach(code, t.memberId, t.sc)
		}
	}
}
