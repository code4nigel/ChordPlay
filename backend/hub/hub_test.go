package hub

import (
	"net/http"
	"net/http/httptest"
	"net/url"
	"testing"
	"time"

	"github.com/gorilla/websocket"
)

func dialTestWS(t *testing.T) (*websocket.Conn, *websocket.Conn) {
	t.Helper()
	serverConnCh := make(chan *websocket.Conn, 1)
	upgrader := websocket.Upgrader{CheckOrigin: func(r *http.Request) bool { return true }}
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		c, err := upgrader.Upgrade(w, r, nil)
		if err != nil {
			return
		}
		serverConnCh <- c
	}))
	t.Cleanup(srv.Close)

	u, err := url.Parse(srv.URL)
	if err != nil {
		t.Fatalf("parse url: %v", err)
	}
	u.Scheme = "ws"
	clientConn, _, err := websocket.DefaultDialer.Dial(u.String(), nil)
	if err != nil {
		t.Fatalf("dial ws: %v", err)
	}
	t.Cleanup(func() { _ = clientConn.Close() })

	select {
	case sc := <-serverConnCh:
		t.Cleanup(func() { _ = sc.Close() })
		return sc, clientConn
	case <-time.After(2 * time.Second):
		t.Fatal("timed out waiting for server websocket")
		return nil, nil
	}
}

func TestBroadcastDoesNotBlockOnStalledPeer(t *testing.T) {
	// Stalled peer has a small outbound queue and never reads from client side.
	stalledServer, stalledClient := dialTestWS(t)
	healthyServer, healthyClient := dialTestWS(t)

	h := NewHub()
	stalledSC := newSafeConnWithConfig(stalledServer, 100*time.Millisecond, 2)
	healthySC := newSafeConnWithConfig(healthyServer, 2*time.Second, 16)

	h.mu.Lock()
	h.sockets["ROOM1"] = map[string]*SafeConn{
		"stalled": stalledSC,
		"healthy": healthySC,
	}
	h.mu.Unlock()

	// Drain healthy client in background; intentionally never read stalledClient.
	received := make(chan string, 10)
	go func() {
		for {
			var msg map[string]interface{}
			if err := healthyClient.ReadJSON(&msg); err != nil {
				return
			}
			if typ, _ := msg["type"].(string); typ != "" {
				received <- typ
			}
		}
	}()
	_ = stalledClient

	start := time.Now()
	for i := 0; i < 6; i++ {
		h.Broadcast("ROOM1", map[string]interface{}{"type": "state", "seq": i}, "")
	}
	elapsed := time.Since(start)
	if elapsed > 250*time.Millisecond {
		t.Fatalf("Broadcast took %v, expected non-blocking dispatch despite stalled peer", elapsed)
	}

	// Healthy peer must receive all 6 frames promptly.
	for i := 0; i < 6; i++ {
		select {
		case got := <-received:
			if got != "state" {
				t.Fatalf("unexpected frame type %q", got)
			}
		case <-time.After(2 * time.Second):
			t.Fatalf("healthy peer timed out waiting for frame %d", i)
		}
	}

	// Wait briefly for stalled peer to be dropped & detached.
	deadline := time.Now().Add(500 * time.Millisecond)
	for time.Now().Before(deadline) {
		online := h.MembersOnline("ROOM1")
		if len(online) == 1 && online[0] == "healthy" {
			return
		}
		time.Sleep(10 * time.Millisecond)
	}
	t.Fatalf("expected stalled peer to be detached, remaining online: %v", h.MembersOnline("ROOM1"))
}

func TestSendAndCloseDeliversByeAndCloses(t *testing.T) {
	srvConn, cliConn := dialTestWS(t)
	h := NewHub()
	sc := h.Attach("ROOM2", "m1", srvConn)
	if sc == nil {
		t.Fatal("expected SafeConn from Attach")
	}

	h.SendAndClose("ROOM2", "m1", map[string]interface{}{
		"type":   "bye",
		"reason": "kicked",
	})

	_ = cliConn.SetReadDeadline(time.Now().Add(2 * time.Second))
	var msg map[string]interface{}
	if err := cliConn.ReadJSON(&msg); err != nil {
		t.Fatalf("expected bye frame before close, got err: %v", err)
	}
	if msg["type"] != "bye" || msg["reason"] != "kicked" {
		t.Fatalf("unexpected bye frame: %#v", msg)
	}

	// Next read must observe connection closure.
	_ = cliConn.SetReadDeadline(time.Now().Add(2 * time.Second))
	if err := cliConn.ReadJSON(&msg); err == nil {
		t.Fatalf("expected connection to close after SendAndClose")
	}
	if online := h.MembersOnline("ROOM2"); len(online) != 0 {
		t.Fatalf("expected member to be detached after SendAndClose, got %v", online)
	}
}
