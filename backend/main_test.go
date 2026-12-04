package main

import (
	"bytes"
	"encoding/json"
	"fmt"
	"net/http"
	"net/http/httptest"
	"net/url"
	"strings"
	"testing"
	"time"

	"github.com/gorilla/websocket"

	"github.com/KabirSinghBhatia/BitChord/backend/clock"
	"github.com/KabirSinghBhatia/BitChord/backend/config"
	"github.com/KabirSinghBhatia/BitChord/backend/presence"
	"github.com/KabirSinghBhatia/BitChord/backend/protocol"
)

func setupTestServer() *httptest.Server {
	mux := http.NewServeMux()
	mux.HandleFunc("GET /{$}", handleRoot)
	mux.HandleFunc("GET /healthz", handleHealthz)
	mux.HandleFunc("GET /api/time", handleTime)
	mux.HandleFunc("POST /api/parties", handleCreateParty)
	mux.HandleFunc("POST /api/parties/{code}/join", handleJoinParty)
	mux.HandleFunc("GET /api/parties/{code}", handleGetParty)
	mux.HandleFunc("GET /api/parties/{code}/preview", handlePreviewParty)
	mux.HandleFunc("POST /api/parties/{code}/leave", handleLeaveParty)
	mux.HandleFunc("POST /api/presence", handlePresence)
	mux.HandleFunc("GET /api/stats/live", handleLiveStats)
	mux.HandleFunc("GET /api/stats/live/badge.svg", handleLiveBadge)
	mux.HandleFunc("GET /invite/{code}", handleInviteLanding)
	mux.HandleFunc("GET /ws/parties/{code}", handleWebSocket)

	return httptest.NewServer(corsMiddleware(mux))
}

func TestRESTEndpoints(t *testing.T) {
	ts := setupTestServer()
	defer ts.Close()

	// 1. Health check
	res, err := http.Get(ts.URL + "/healthz")
	if err != nil || res.StatusCode != http.StatusOK {
		t.Fatalf("GET /healthz failed: status %v, err %v", res.StatusCode, err)
	}
	var health map[string]interface{}
	_ = json.NewDecoder(res.Body).Decode(&health)
	if health["ok"] != true {
		t.Fatalf("Expected ok: true in healthz")
	}

	// 1b. Non-existent subpaths must return 404, not root 200
	resBogusHealth, err := http.Get(ts.URL + "/1324/healthz")
	if err != nil || resBogusHealth.StatusCode != http.StatusNotFound {
		t.Fatalf("Expected 404 for /1324/healthz, got %v, err %v", resBogusHealth.StatusCode, err)
	}
	resBogusPath, err := http.Get(ts.URL + "/1324")
	if err != nil || resBogusPath.StatusCode != http.StatusNotFound {
		t.Fatalf("Expected 404 for /1324, got %v, err %v", resBogusPath.StatusCode, err)
	}

	// 2. Server time
	resTime, err := http.Get(ts.URL + "/api/time")
	if err != nil || resTime.StatusCode != http.StatusOK {
		t.Fatalf("GET /api/time failed: status %v, err %v", resTime.StatusCode, err)
	}
	var timeResp map[string]interface{}
	_ = json.NewDecoder(resTime.Body).Decode(&timeResp)
	if _, ok := timeResp["serverMs"].(float64); !ok {
		t.Fatalf("Expected numeric serverMs")
	}

	// 3. Create Party
	createBody := map[string]string{
		"userId":      "u_alice",
		"deviceId":    "d_alice",
		"displayName": "Alice",
	}
	b, _ := json.Marshal(createBody)
	createRes, err := http.Post(ts.URL+"/api/parties", "application/json", bytes.NewReader(b))
	if err != nil || createRes.StatusCode != http.StatusCreated {
		t.Fatalf("POST /api/parties failed: status %v, err %v", createRes.StatusCode, err)
	}
	var partyResp map[string]interface{}
	_ = json.NewDecoder(createRes.Body).Decode(&partyResp)

	code, _ := partyResp["code"].(string)
	token, _ := partyResp["token"].(string)
	if code == "" || token == "" {
		t.Fatalf("Expected code and token in response")
	}

	// 4. Join Party
	joinBody := map[string]string{
		"userId":      "u_bob",
		"deviceId":    "d_bob",
		"displayName": "Bob",
	}
	jb, _ := json.Marshal(joinBody)
	joinRes, err := http.Post(fmt.Sprintf("%s/api/parties/%s/join", ts.URL, code), "application/json", bytes.NewReader(jb))
	if err != nil || joinRes.StatusCode != http.StatusOK {
		t.Fatalf("POST /api/parties/%s/join failed: status %v", code, joinRes.StatusCode)
	}

	// 5. Get Party with token
	req, _ := http.NewRequest("GET", fmt.Sprintf("%s/api/parties/%s", ts.URL, code), nil)
	req.Header.Set("Authorization", "Bearer "+token)
	getRes, err := http.DefaultClient.Do(req)
	if err != nil || getRes.StatusCode != http.StatusOK {
		t.Fatalf("GET /api/parties/%s failed with token: status %v", code, getRes.StatusCode)
	}

	// 6. Get Party without token should be 401
	unauthReq, _ := http.NewRequest("GET", fmt.Sprintf("%s/api/parties/%s", ts.URL, code), nil)
	unauthRes, err := http.DefaultClient.Do(unauthReq)
	if err != nil || unauthRes.StatusCode != http.StatusUnauthorized {
		t.Fatalf("Expected 401 Unauthorized, got %v", unauthRes.StatusCode)
	}
}

func TestWebSocketFlow(t *testing.T) {
	ts := setupTestServer()
	defer ts.Close()

	// Create Party
	createBody := map[string]string{
		"userId":      "u1",
		"deviceId":    "d1",
		"displayName": "Host",
	}
	b, _ := json.Marshal(createBody)
	res, _ := http.Post(ts.URL+"/api/parties", "application/json", bytes.NewReader(b))
	var pResp map[string]interface{}
	_ = json.NewDecoder(res.Body).Decode(&pResp)
	code := pResp["code"].(string)
	token := pResp["token"].(string)

	// Connect WebSocket
	u, _ := url.Parse(ts.URL)
	u.Scheme = "ws"
	u.Path = fmt.Sprintf("/ws/parties/%s", code)
	headers := http.Header{}
	headers.Set("Authorization", "Bearer "+token)
	ws, _, err := websocket.DefaultDialer.Dial(u.String(), headers)
	if err != nil {
		t.Fatalf("WebSocket connection failed: %v", err)
	}
	defer ws.Close()

	// 1. Should receive welcome frame
	var welcome map[string]interface{}
	_ = ws.SetReadDeadline(time.Now().Add(2 * time.Second))
	if err := ws.ReadJSON(&welcome); err != nil {
		t.Fatalf("Failed to read welcome frame: %v", err)
	}
	if welcome["type"] != protocol.FrameWelcome {
		t.Fatalf("Expected welcome frame, got: %v", welcome["type"])
	}

	// 2. May receive members frame from broadcast
	_ = ws.SetReadDeadline(time.Now().Add(500 * time.Millisecond))
	var nextFrame map[string]interface{}
	if err := ws.ReadJSON(&nextFrame); err == nil {
		if nextFrame["type"] != protocol.FrameMembers && nextFrame["type"] != protocol.FrameState {
			t.Logf("Received broadcast frame: %v", nextFrame["type"])
		}
	}

	// 3. Send Ping, expect Pong
	ping := map[string]interface{}{
		"type":     protocol.FramePing,
		"clientMs": 123456789,
	}
	if err := ws.WriteJSON(ping); err != nil {
		t.Fatalf("Failed to write ping: %v", err)
	}

	var pong map[string]interface{}
	for {
		_ = ws.SetReadDeadline(time.Now().Add(2 * time.Second))
		if err := ws.ReadJSON(&pong); err != nil {
			t.Fatalf("Failed to read pong: %v", err)
		}
		if pong["type"] == protocol.FramePong {
			break
		}
	}
	if pong["clientMs"] != float64(123456789) {
		t.Errorf("Expected pong clientMs to match, got %v", pong["clientMs"])
	}

	// 4. Send queueAdd control
	addControl := map[string]interface{}{
		"type":   protocol.FrameControl,
		"action": protocol.ActionQueueAdd,
		"track": map[string]interface{}{
			"videoId": "abc_song",
			"title":   "Test Song",
			"artist":  "Artist",
		},
	}
	if err := ws.WriteJSON(addControl); err != nil {
		t.Fatalf("Failed to send queueAdd: %v", err)
	}

	// Read until queue frame or state frame received
	var receivedQueue bool
	for i := 0; i < 5; i++ {
		_ = ws.SetReadDeadline(time.Now().Add(2 * time.Second))
		var f map[string]interface{}
		if err := ws.ReadJSON(&f); err != nil {
			break
		}
		if f["type"] == protocol.FrameQueue {
			receivedQueue = true
			qData, _ := f["queue"].(map[string]interface{})
			items, _ := qData["items"].([]interface{})
			if len(items) != 1 {
				t.Errorf("Expected 1 item in queue, got %d", len(items))
			}
			break
		}
	}
	if !receivedQueue {
		t.Fatalf("Expected queue broadcast after queueAdd")
	}
}

func TestCreateRateLimiter(t *testing.T) {
	limiter := newIPRateLimiter(time.Minute, 2, 100)
	if !limiter.Allow("203.0.113.10") || !limiter.Allow("203.0.113.10") {
		t.Fatal("expected the first two creations from an IP to be allowed")
	}
	if limiter.Allow("203.0.113.10") {
		t.Fatal("expected the third creation from an IP to be rate limited")
	}
	if !limiter.Allow("203.0.113.11") {
		t.Fatal("expected a separate IP to have its own allowance")
	}
}

func TestRateLimiterFreesExpiredEntriesWhenFull(t *testing.T) {
	now := time.Unix(1_700_000_000, 0)
	limiter := newIPRateLimiter(time.Minute, 1, 2)
	limiter.now = func() time.Time { return now }

	if !limiter.Allow("203.0.113.20") {
		t.Fatal("expected the first IP to fit")
	}
	now = now.Add(30 * time.Second)
	if !limiter.Allow("203.0.113.21") {
		t.Fatal("expected the second IP to fit")
	}

	// Advance so 203.0.113.20 is expired while 203.0.113.21 is still active.
	now = now.Add(35 * time.Second)
	if !limiter.Allow("203.0.113.22") {
		t.Fatal("expected expired entry to be swept to admit the new IP")
	}
	if _, ok := limiter.entries["203.0.113.20"]; ok {
		t.Fatal("expected expired entry 203.0.113.20 to be evicted")
	}
	if _, ok := limiter.entries["203.0.113.21"]; !ok {
		t.Fatal("expected active entry 203.0.113.21 to be preserved")
	}
	if limiter.Allow("203.0.113.21") {
		t.Fatal("expected active entry 203.0.113.21 to still enforce its limit")
	}
}

func TestRateLimiterEvictsOldestWhenAtCapacity(t *testing.T) {
	now := time.Unix(1_700_000_000, 0)
	limiter := newIPRateLimiter(time.Minute, 2, 2)
	limiter.now = func() time.Time { return now }

	if !limiter.Allow("198.51.100.1") {
		t.Fatal("expected IP1 to be allowed")
	}
	now = now.Add(100 * time.Millisecond)
	if !limiter.Allow("198.51.100.2") {
		t.Fatal("expected IP2 to be allowed")
	}
	// Touch IP1 so IP2 becomes the oldest-seen entry.
	now = now.Add(100 * time.Millisecond)
	if !limiter.Allow("198.51.100.1") {
		t.Fatal("expected second request for IP1 to be allowed")
	}

	// Table is full with no expired buckets; IP3 must still be allowed by evicting IP2 (LRU).
	now = now.Add(100 * time.Millisecond)
	if !limiter.Allow("198.51.100.3") {
		t.Fatal("expected new legitimate IP3 to be allowed when table is at capacity")
	}
	if len(limiter.entries) != 2 {
		t.Fatalf("expected limiter size to remain bounded at 2, got %d", len(limiter.entries))
	}
	if _, ok := limiter.entries["198.51.100.2"]; ok {
		t.Fatal("expected oldest-seen entry IP2 to be evicted")
	}
	if limiter.Allow("198.51.100.1") {
		t.Fatal("expected recently seen IP1 to still be tracked and enforce limit")
	}
}

func TestClientIP(t *testing.T) {
	oldTrust := config.TrustProxy
	oldHops := config.TrustProxyHops
	t.Cleanup(func() {
		config.TrustProxy = oldTrust
		config.TrustProxyHops = oldHops
	})

	// 1. TrustProxy disabled ignores XFF and uses RemoteAddr host.
	config.TrustProxy = false
	config.TrustProxyHops = 1
	r := httptest.NewRequest(http.MethodGet, "/", nil)
	r.RemoteAddr = "192.0.2.10:5555"
	r.Header.Set("X-Forwarded-For", "1.2.3.4, 203.0.113.5")
	if got := clientIP(r); got != "192.0.2.10" {
		t.Fatalf("TrustProxy=false: got %q, want 192.0.2.10", got)
	}

	// 2. TrustProxy enabled (1 hop, Render) takes rightmost valid IP, ignoring spoofed leftmost.
	config.TrustProxy = true
	config.TrustProxyHops = 1
	if got := clientIP(r); got != "203.0.113.5" {
		t.Fatalf("TrustProxy=true (1 hop): got %q, want 203.0.113.5", got)
	}

	// 3. Multiple X-Forwarded-For header lines take rightmost entry across headers.
	rMulti := httptest.NewRequest(http.MethodGet, "/", nil)
	rMulti.RemoteAddr = "10.0.0.1:443"
	rMulti.Header.Add("X-Forwarded-For", "1.2.3.4")
	rMulti.Header.Add("X-Forwarded-For", "198.51.100.42, ")
	if got := clientIP(rMulti); got != "198.51.100.42" {
		t.Fatalf("Multiple XFF headers: got %q, want 198.51.100.42", got)
	}

	// 4. IPv6 with port is normalized cleanly.
	rV6 := httptest.NewRequest(http.MethodGet, "/", nil)
	rV6.RemoteAddr = "10.0.0.1:443"
	rV6.Header.Set("X-Forwarded-For", "1.2.3.4, [2001:db8::1]:1234")
	if got := clientIP(rV6); got != "2001:db8::1" {
		t.Fatalf("IPv6 XFF: got %q, want 2001:db8::1", got)
	}

	// 5. Invalid rightmost XFF falls back to RemoteAddr host.
	rBad := httptest.NewRequest(http.MethodGet, "/", nil)
	rBad.RemoteAddr = "192.0.2.99:9000"
	rBad.Header.Set("X-Forwarded-For", "203.0.113.5, not-an-ip")
	if got := clientIP(rBad); got != "192.0.2.99" {
		t.Fatalf("Invalid rightmost XFF: got %q, want 192.0.2.99", got)
	}

	// 6. Configurable multi-hop proxy count.
	config.TrustProxyHops = 2
	rTwoHops := httptest.NewRequest(http.MethodGet, "/", nil)
	rTwoHops.RemoteAddr = "10.0.0.2:443"
	rTwoHops.Header.Set("X-Forwarded-For", "1.2.3.4, 198.51.100.7, 172.16.0.1")
	if got := clientIP(rTwoHops); got != "198.51.100.7" {
		t.Fatalf("2-hop XFF: got %q, want 198.51.100.7", got)
	}
	rShort := httptest.NewRequest(http.MethodGet, "/", nil)
	rShort.RemoteAddr = "192.0.2.50:8080"
	rShort.Header.Set("X-Forwarded-For", "1.2.3.4")
	if got := clientIP(rShort); got != "192.0.2.50" {
		t.Fatalf("Insufficient hops XFF: got %q, want 192.0.2.50", got)
	}
}

func TestJoinAndPreviewRateLimits(t *testing.T) {
	oldJoin := joinLimiter
	oldPreview := previewLimiter
	oldTrust := config.TrustProxy
	oldHops := config.TrustProxyHops
	t.Cleanup(func() {
		joinLimiter = oldJoin
		previewLimiter = oldPreview
		config.TrustProxy = oldTrust
		config.TrustProxyHops = oldHops
	})

	config.TrustProxy = true
	config.TrustProxyHops = 1
	joinLimiter = newIPRateLimiter(time.Minute, 2, 100)
	previewLimiter = newIPRateLimiter(time.Minute, 2, 100)

	p, err := store.Create()
	if err != nil {
		t.Fatalf("Create party failed: %v", err)
	}
	t.Cleanup(func() { store.Drop(p.Code) })

	ts := setupTestServer()
	defer ts.Close()

	// Preview rate limit per IP
	for i := 0; i < 2; i++ {
		req, _ := http.NewRequest(http.MethodGet, fmt.Sprintf("%s/api/parties/%s/preview", ts.URL, p.Code), nil)
		req.Header.Set("X-Forwarded-For", "203.0.113.100")
		res, err := http.DefaultClient.Do(req)
		if err != nil || res.StatusCode != http.StatusOK {
			t.Fatalf("preview %d: status=%v err=%v", i, res.StatusCode, err)
		}
	}
	reqBlocked, _ := http.NewRequest(http.MethodGet, fmt.Sprintf("%s/api/parties/%s/preview", ts.URL, p.Code), nil)
	reqBlocked.Header.Set("X-Forwarded-For", "203.0.113.100")
	resBlocked, err := http.DefaultClient.Do(reqBlocked)
	if err != nil || resBlocked.StatusCode != http.StatusTooManyRequests {
		t.Fatalf("expected 429 on third preview from same IP, got %v err=%v", resBlocked.StatusCode, err)
	}
	reqOtherPreview, _ := http.NewRequest(http.MethodGet, fmt.Sprintf("%s/api/parties/%s/preview", ts.URL, p.Code), nil)
	reqOtherPreview.Header.Set("X-Forwarded-For", "203.0.113.101")
	resOtherPreview, err := http.DefaultClient.Do(reqOtherPreview)
	if err != nil || resOtherPreview.StatusCode != http.StatusOK {
		t.Fatalf("expected different IP preview to succeed, got %v err=%v", resOtherPreview.StatusCode, err)
	}

	// Join rate limit per IP
	for i := 0; i < 2; i++ {
		body := fmt.Sprintf(`{"userId":"u_%d","deviceId":"d_rate_%d","displayName":"User %d"}`, i, i, i)
		req, _ := http.NewRequest(http.MethodPost, fmt.Sprintf("%s/api/parties/%s/join", ts.URL, p.Code), strings.NewReader(body))
		req.Header.Set("Content-Type", "application/json")
		req.Header.Set("X-Forwarded-For", "203.0.113.100")
		res, err := http.DefaultClient.Do(req)
		if err != nil || res.StatusCode != http.StatusOK {
			t.Fatalf("join %d: status=%v err=%v", i, res.StatusCode, err)
		}
	}
	joinBlocked, _ := http.NewRequest(http.MethodPost, fmt.Sprintf("%s/api/parties/%s/join", ts.URL, p.Code), strings.NewReader(`{"userId":"u_3","deviceId":"d_rate_3","displayName":"User 3"}`))
	joinBlocked.Header.Set("Content-Type", "application/json")
	joinBlocked.Header.Set("X-Forwarded-For", "203.0.113.100")
	resJoinBlocked, err := http.DefaultClient.Do(joinBlocked)
	if err != nil || resJoinBlocked.StatusCode != http.StatusTooManyRequests {
		t.Fatalf("expected 429 on third join from same IP, got %v err=%v", resJoinBlocked.StatusCode, err)
	}
	joinOther, _ := http.NewRequest(http.MethodPost, fmt.Sprintf("%s/api/parties/%s/join", ts.URL, p.Code), strings.NewReader(`{"userId":"u_4","deviceId":"d_rate_4","displayName":"User 4"}`))
	joinOther.Header.Set("Content-Type", "application/json")
	joinOther.Header.Set("X-Forwarded-For", "203.0.113.101")
	resJoinOther, err := http.DefaultClient.Do(joinOther)
	if err != nil || resJoinOther.StatusCode != http.StatusOK {
		t.Fatalf("expected different IP join to succeed, got %v err=%v", resJoinOther.StatusCode, err)
	}
}

func TestJoinRejoinAuthHTTP(t *testing.T) {
	oldJoin := joinLimiter
	oldCreate := createLimiter
	t.Cleanup(func() {
		joinLimiter = oldJoin
		createLimiter = oldCreate
	})
	joinLimiter = newIPRateLimiter(time.Minute, 100, 100)
	createLimiter = newIPRateLimiter(time.Minute, 100, 100)

	ts := setupTestServer()
	defer ts.Close()

	createRes, err := http.Post(ts.URL+"/api/parties", "application/json", strings.NewReader(`{"userId":"u_host","deviceId":"dev_host","displayName":"Host"}`))
	if err != nil || createRes.StatusCode != http.StatusCreated {
		t.Fatalf("create failed: status=%v err=%v", createRes.StatusCode, err)
	}
	var created map[string]interface{}
	_ = json.NewDecoder(createRes.Body).Decode(&created)
	code := created["code"].(string)
	token1 := created["token"].(string)
	t.Cleanup(func() { store.Drop(code) })

	// 1. Hijack attempt with matching deviceId but no token fails with 401.
	spoofRes, err := http.Post(fmt.Sprintf("%s/api/parties/%s/join", ts.URL, code), "application/json", strings.NewReader(`{"userId":"u_evil","deviceId":"dev_host","displayName":"Evil"}`))
	if err != nil || spoofRes.StatusCode != http.StatusUnauthorized {
		t.Fatalf("expected 401 on spoofed deviceId without token, got %v err=%v", spoofRes.StatusCode, err)
	}

	// 2. Host's existing token still works.
	getReq, _ := http.NewRequest(http.MethodGet, fmt.Sprintf("%s/api/parties/%s", ts.URL, code), nil)
	getReq.Header.Set("Authorization", "Bearer "+token1)
	getRes, err := http.DefaultClient.Do(getReq)
	if err != nil || getRes.StatusCode != http.StatusOK {
		t.Fatalf("expected original host token to remain valid, got %v err=%v", getRes.StatusCode, err)
	}

	// 3. Rejoin with Authorization Bearer token succeeds and keeps token idempotent.
	rejoinReq, _ := http.NewRequest(http.MethodPost, fmt.Sprintf("%s/api/parties/%s/join", ts.URL, code), strings.NewReader(`{"userId":"u_host","deviceId":"dev_host","displayName":"Host Bearer"}`))
	rejoinReq.Header.Set("Content-Type", "application/json")
	rejoinReq.Header.Set("Authorization", "Bearer "+token1)
	rejoinRes, err := http.DefaultClient.Do(rejoinReq)
	if err != nil || rejoinRes.StatusCode != http.StatusOK {
		t.Fatalf("expected Bearer rejoin to succeed, got %v err=%v", rejoinRes.StatusCode, err)
	}
	var rejoined map[string]interface{}
	_ = json.NewDecoder(rejoinRes.Body).Decode(&rejoined)
	token2 := rejoined["token"].(string)
	if token2 != token1 {
		t.Fatalf("expected idempotent token on valid rejoin, got changed token")
	}

	// 4. Rejoin with body sessionToken succeeds and keeps token idempotent.
	bodyRejoin := fmt.Sprintf(`{"userId":"u_host","deviceId":"dev_host","displayName":"Host Body","sessionToken":%q}`, token2)
	bodyRes, err := http.Post(fmt.Sprintf("%s/api/parties/%s/join", ts.URL, code), "application/json", strings.NewReader(bodyRejoin))
	if err != nil || bodyRes.StatusCode != http.StatusOK {
		t.Fatalf("expected body sessionToken rejoin to succeed, got %v err=%v", bodyRes.StatusCode, err)
	}
	var rejoinedBody map[string]interface{}
	_ = json.NewDecoder(bodyRes.Body).Decode(&rejoinedBody)
	token3 := rejoinedBody["token"].(string)
	if token3 != token2 {
		t.Fatalf("expected idempotent token on body sessionToken rejoin")
	}

	// 5. Query-parameter token must be rejected so credentials never travel in URLs.
	queryRes, err := http.Post(fmt.Sprintf("%s/api/parties/%s/join?token=%s", ts.URL, code, url.QueryEscape(token3)), "application/json", strings.NewReader(`{"userId":"u_host","deviceId":"dev_host","displayName":"Host Query"}`))
	if err != nil || queryRes.StatusCode != http.StatusUnauthorized {
		t.Fatalf("expected 401 when query token is used for rejoin, got %v err=%v", queryRes.StatusCode, err)
	}
}

func postPresence(t *testing.T, ts *httptest.Server, body string, origin string) *http.Response {
	t.Helper()
	req, _ := http.NewRequest(http.MethodPost, ts.URL+"/api/presence", strings.NewReader(body))
	req.Header.Set("Content-Type", "application/json")
	if origin != "" {
		req.Header.Set("Origin", origin)
	}
	res, err := http.DefaultClient.Do(req)
	if err != nil {
		t.Fatalf("POST /api/presence failed: %v", err)
	}
	return res
}

func liveStats(t *testing.T, ts *httptest.Server) presence.Counts {
	t.Helper()
	res, err := http.Get(ts.URL + "/api/stats/live")
	if err != nil || res.StatusCode != http.StatusOK {
		t.Fatalf("GET /api/stats/live failed: status %v, err %v", res.StatusCode, err)
	}
	if got := res.Header.Get("Access-Control-Allow-Origin"); got != "*" {
		t.Fatalf("stats must be readable from any site, got Access-Control-Allow-Origin %q", got)
	}
	var counts presence.Counts
	if err := json.NewDecoder(res.Body).Decode(&counts); err != nil {
		t.Fatalf("decode stats: %v", err)
	}
	return counts
}

func TestPresence(t *testing.T) {
	presenceTracker = presence.NewTracker(6*time.Minute, 1000)
	presenceLimiter = newIPRateLimiter(time.Minute, 100, 100)
	ts := setupTestServer()
	defer ts.Close()

	const phone = "3f2b8c1e-9a4d-4e6f-8b7a-1c2d3e4f5a6b"
	const pc = "7c1d2e3f-4a5b-4c6d-8e7f-9a0b1c2d3e4f"

	res := postPresence(t, ts, `{"id":"`+phone+`","platform":"android","open":true}`, "")
	if res.StatusCode != http.StatusOK {
		t.Fatalf("android ping: status %d", res.StatusCode)
	}
	var reply map[string]int
	_ = json.NewDecoder(res.Body).Decode(&reply)
	if reply["intervalSec"] != config.PresenceIntervalSec {
		t.Fatalf("expected intervalSec %d, got %v", config.PresenceIntervalSec, reply)
	}
	postPresence(t, ts, `{"id":"`+pc+`","platform":"pc","open":true}`, "")
	// The same install pinging again is still one install.
	postPresence(t, ts, `{"id":"`+phone+`","platform":"android","open":true}`, "")

	presenceTracker.Sweep(clock.NowMs())
	if got := liveStats(t, ts); got.Online != 2 || got.Android != 1 || got.PC != 1 {
		t.Fatalf("got %+v, want 2 online (1 android, 1 pc)", got)
	}

	postPresence(t, ts, `{"id":"`+pc+`","platform":"pc","open":false}`, "")
	presenceTracker.Sweep(clock.NowMs())
	if got := liveStats(t, ts); got.Online != 1 || got.PC != 0 {
		t.Fatalf("got %+v, want the closed pc gone", got)
	}

	rejected := []struct {
		name   string
		body   string
		origin string
		status int
	}{
		{"unknown platform", `{"id":"` + pc + `","platform":"ios","open":true}`, "", http.StatusUnprocessableEntity},
		{"desktop is not a platform name", `{"id":"` + pc + `","platform":"desktop","open":true}`, "", http.StatusUnprocessableEntity},
		{"bad id", `{"id":"abc","platform":"pc","open":true}`, "", http.StatusUnprocessableEntity},
		{"missing open", `{"id":"` + pc + `","platform":"pc"}`, "", http.StatusUnprocessableEntity},
		{"from a browser", `{"id":"` + pc + `","platform":"pc","open":true}`, "https://example.com", http.StatusForbidden},
	}
	for _, c := range rejected {
		if res := postPresence(t, ts, c.body, c.origin); res.StatusCode != c.status {
			t.Errorf("%s: status %d, want %d", c.name, res.StatusCode, c.status)
		}
	}
	presenceTracker.Sweep(clock.NowMs())
	if got := liveStats(t, ts); got.Online != 1 {
		t.Fatalf("rejected pings changed the count: %+v", got)
	}
}

func TestPresenceRateLimit(t *testing.T) {
	presenceTracker = presence.NewTracker(6*time.Minute, 1000)
	presenceLimiter = newIPRateLimiter(time.Minute, 2, 100)
	ts := setupTestServer()
	defer ts.Close()

	body := `{"id":"3f2b8c1e-9a4d-4e6f-8b7a-1c2d3e4f5a6b","platform":"android","open":true}`
	postPresence(t, ts, body, "")
	postPresence(t, ts, body, "")
	if res := postPresence(t, ts, body, ""); res.StatusCode != http.StatusTooManyRequests {
		t.Fatalf("third ping in a minute: status %d, want 429", res.StatusCode)
	}
}

func TestLiveBadge(t *testing.T) {
	presenceTracker = presence.NewTracker(6*time.Minute, 1000)
	presenceLimiter = newIPRateLimiter(time.Minute, 100, 100)
	ts := setupTestServer()
	defer ts.Close()

	postPresence(t, ts, `{"id":"3f2b8c1e-9a4d-4e6f-8b7a-1c2d3e4f5a6b","platform":"android","open":true}`, "")
	presenceTracker.Sweep(clock.NowMs())

	res, err := http.Get(ts.URL + "/api/stats/live/badge.svg")
	if err != nil || res.StatusCode != http.StatusOK {
		t.Fatalf("GET badge failed: status %v, err %v", res.StatusCode, err)
	}
	// GitHub's camo proxy only refetches when the origin says not to cache.
	if got := res.Header.Get("Cache-Control"); !strings.Contains(got, "no-cache") {
		t.Fatalf("badge must not be cached, got Cache-Control %q", got)
	}
	var body bytes.Buffer
	_, _ = body.ReadFrom(res.Body)
	// shields.io's own render of "LISTENING NOW: 1", so the badge looks unchanged.
	want := `<svg xmlns="http://www.w3.org/2000/svg" width="156.5" height="28" role="img" aria-label="LISTENING NOW: 1"><title>LISTENING NOW: 1</title><g shape-rendering="crispEdges"><rect width="124.25" height="28" fill="#0d1117"/><rect x="124.25" width="32.25" height="28" fill="#fb4f67"/></g><g fill="#fff" text-anchor="middle" font-family="Verdana,Geneva,DejaVu Sans,sans-serif" text-rendering="geometricPrecision" font-size="100"><text transform="scale(.1)" x="621.25" y="175" textLength="1002.5">LISTENING NOW</text><text transform="scale(.1)" x="1403.75" y="175" textLength="82.5" font-weight="bold">1</text></g></svg>`
	if body.String() != want {
		t.Fatalf("badge svg differs from shields:\n got %s\nwant %s", body.String(), want)
	}
}

func TestRequestOrigin(t *testing.T) {
	r := httptest.NewRequest("GET", "http://example.com/invite/ABC123", nil)
	r.Header.Set("X-Forwarded-Proto", "https")

	// Without JAM_TRUST_PROXY the forwarded proto is ignored.
	if got := requestOrigin(r); got != "http://example.com" {
		t.Errorf("Expected http://example.com, got %s", got)
	}

	config.TrustProxy = true
	t.Cleanup(func() { config.TrustProxy = false })
	if got := requestOrigin(r); got != "https://example.com" {
		t.Errorf("Expected https://example.com, got %s", got)
	}

	// An explicit public origin wins over request headers.
	config.PublicOrigin = "https://party.example.com"
	t.Cleanup(func() { config.PublicOrigin = "" })
	if got := requestOrigin(r); got != "https://party.example.com" {
		t.Errorf("Expected https://party.example.com, got %s", got)
	}

	// When unset it falls back to inference.
	config.PublicOrigin = ""
	if got := requestOrigin(r); got != "https://example.com" {
		t.Errorf("Expected fallback to https://example.com, got %s", got)
	}
}

func TestInviteDeepLinkUsesPublicOrigin(t *testing.T) {
	ts := setupTestServer()
	defer ts.Close()

	p, err := store.Create()
	if err != nil {
		t.Fatalf("Party creation failed: %v", err)
	}

	config.PublicOrigin = "https://party.example.com"
	t.Cleanup(func() { config.PublicOrigin = "" })

	res, err := http.Get(ts.URL + "/invite/" + p.Code)
	if err != nil {
		t.Fatalf("GET /invite/%s failed: %v", p.Code, err)
	}
	buf := new(bytes.Buffer)
	_, _ = buf.ReadFrom(res.Body)
	content := buf.String()

	if !strings.Contains(content, "server=https%3A%2F%2Fparty.example.com") {
		t.Errorf("Expected deep link to carry the public origin, got: %s", content)
	}
	if strings.Contains(content, "server=http%3A") {
		t.Errorf("Expected no http server URL in deep link, got: %s", content)
	}
}

func TestInviteLanding(t *testing.T) {
	ts := setupTestServer()
	defer ts.Close()

	// 1. Non-existent party
	res, err := http.Get(ts.URL + "/invite/ZZZZZZ")
	if err != nil {
		t.Fatalf("GET /invite/ZZZZZZ failed: %v", err)
	}
	if res.StatusCode != http.StatusNotFound {
		t.Errorf("Expected 404 for non-existent party, got %d", res.StatusCode)
	}

	// 2. Create an active party directly in store
	p, err := store.Create()
	if err != nil {
		t.Fatalf("Party creation failed: %v", err)
	}
	code := p.Code

	// 3. Active party landing page
	resActive, err := http.Get(ts.URL + "/invite/" + code)
	if err != nil {
		t.Fatalf("GET /invite/%s failed: %v", code, err)
	}
	if resActive.StatusCode != http.StatusOK {
		t.Errorf("Expected 200 for active party invite, got %d", resActive.StatusCode)
	}
	buf := new(bytes.Buffer)
	_, _ = buf.ReadFrom(resActive.Body)
	content := buf.String()

	expectedDeepLinkPrefix := "bitchord://party/" + code
	if !strings.Contains(content, expectedDeepLinkPrefix) {
		t.Errorf("Expected HTML content to contain deep link %s", expectedDeepLinkPrefix)
	}
	if !strings.Contains(content, code) {
		t.Errorf("Expected HTML content to contain party code %s", code)
	}
}
