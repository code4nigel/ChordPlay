package party

import (
	"testing"
)

func newTestParty(t *testing.T) *Party {
	t.Helper()
	store := NewPartyStore()
	p, err := store.Create()
	if err != nil {
		t.Fatalf("create party: %v", err)
	}
	return p
}

func joinErr(t *testing.T, err error) *PartyError {
	t.Helper()
	if err == nil {
		t.Fatalf("expected a rejoin to be refused, got nil error")
	}
	pe, ok := err.(*PartyError)
	if !ok {
		t.Fatalf("expected *PartyError, got %T: %v", err, err)
	}
	return pe
}

func TestRejoinWithoutTokenIsRefusedAndChangesNothing(t *testing.T) {
	p := newTestParty(t)
	host, err := p.Join("u_host", "d_host", "Host", nil)
	if err != nil {
		t.Fatalf("initial join: %v", err)
	}
	tokenBefore, nameBefore := host.Token, host.DisplayName

	_, err = p.Join("u_attacker", "d_host", "Attacker", nil)
	pe := joinErr(t, err)
	if pe.Status != 401 || pe.Code != "rejoin_auth_required" {
		t.Fatalf("got %d/%s, want 401/rejoin_auth_required", pe.Status, pe.Code)
	}

	if host.DisplayName != nameBefore {
		t.Errorf("display name changed on a refused rejoin: %q", host.DisplayName)
	}
	if host.Token != tokenBefore {
		t.Errorf("token changed on a refused rejoin")
	}
	if !host.IsHost {
		t.Errorf("host flag changed on a refused rejoin")
	}
	if len(p.Members) != 1 {
		t.Errorf("member count changed on a refused rejoin: %d", len(p.Members))
	}
}

func TestRejoinWithWrongTokenIsRefused(t *testing.T) {
	p := newTestParty(t)
	host, err := p.Join("u_host", "d_host", "Host", nil)
	if err != nil {
		t.Fatalf("initial join: %v", err)
	}

	for _, wrong := range []string{"deadbeef", host.Token + "0", host.Token[:len(host.Token)-1]} {
		_, err := p.JoinWithToken("u_host", "d_host", "Host", nil, wrong)
		pe := joinErr(t, err)
		if pe.Status != 401 {
			t.Fatalf("token %q: got status %d, want 401", wrong, pe.Status)
		}
	}
}

func TestRejoinWithValidTokenRestoresTheSameMemberIdempotently(t *testing.T) {
	p := newTestParty(t)
	host, err := p.Join("u_host", "d_host", "Host", nil)
	if err != nil {
		t.Fatalf("initial join: %v", err)
	}

	again, err := p.JoinWithToken("u_host", "d_host", "Renamed", nil, host.Token)
	if err != nil {
		t.Fatalf("valid rejoin refused: %v", err)
	}
	if again.MemberId != host.MemberId {
		t.Errorf("rejoin made a new member: %s != %s", again.MemberId, host.MemberId)
	}
	if !again.IsHost {
		t.Errorf("host ownership lost across a valid rejoin")
	}
	if again.Token != host.Token {
		t.Errorf("token rotated on rejoin; a lost response would lock the device out")
	}
	if again.DisplayName != "Renamed" {
		t.Errorf("display name not updated: %q", again.DisplayName)
	}
}

func TestATokenCannotReclaimSomeoneElsesMembership(t *testing.T) {
	p := newTestParty(t)
	host, err := p.Join("u_host", "d_host", "Host", nil)
	if err != nil {
		t.Fatalf("host join: %v", err)
	}
	listener, err := p.Join("u_listener", "d_listener", "Listener", nil)
	if err != nil {
		t.Fatalf("listener join: %v", err)
	}

	if _, err := p.JoinWithToken("u_listener", "d_host", "Listener", nil, listener.Token); err == nil {
		t.Fatalf("another member's token reclaimed the host membership")
	}
	if _, err := p.JoinWithToken("u_host", "d_listener", "Host", nil, host.Token); err == nil {
		t.Fatalf("the host's token reclaimed the listener membership")
	}

	other := newTestParty(t)
	otherHost, err := other.Join("u_host", "d_other", "Host", nil)
	if err != nil {
		t.Fatalf("other party join: %v", err)
	}
	if _, err := p.JoinWithToken("u_host", "d_host", "Host", nil, otherHost.Token); err == nil {
		t.Fatalf("a token from another party authenticated this membership")
	}
}

func TestLeavingInvalidatesTheOldToken(t *testing.T) {
	p := newTestParty(t)
	host, err := p.Join("u_host", "d_host", "Host", nil)
	if err != nil {
		t.Fatalf("host join: %v", err)
	}
	guest, err := p.Join("u_guest", "d_guest", "Guest", nil)
	if err != nil {
		t.Fatalf("guest join: %v", err)
	}
	oldToken := guest.Token
	if p.Remove(guest.MemberId) == nil {
		t.Fatalf("remove returned no member")
	}

	back, err := p.JoinWithToken("u_guest", "d_guest", "Guest", nil, oldToken)
	if err != nil {
		t.Fatalf("a departed device must be able to join again: %v", err)
	}
	if back.MemberId == guest.MemberId {
		t.Errorf("the removed membership was reused")
	}
	if back.Token == oldToken {
		t.Errorf("the old token was reissued after the membership was removed")
	}
	if back.IsHost {
		t.Errorf("a rejoining guest became host")
	}
	if !host.IsHost {
		t.Errorf("host changed while a guest left and returned")
	}
}

func TestConcurrentRejoinKeepsOneMembershipAndOneHost(t *testing.T) {
	p := newTestParty(t)
	host, err := p.Join("u_host", "d_host", "Host", nil)
	if err != nil {
		t.Fatalf("host join: %v", err)
	}

	done := make(chan error, 8)
	for i := 0; i < 4; i++ {
		go func() {
			p.Lock()
			_, err := p.JoinWithToken("u_host", "d_host", "Host", nil, host.Token)
			p.Unlock()
			done <- err
		}()
		go func() {
			p.Lock()
			_, err := p.JoinWithToken("u_host", "d_host", "Host", nil, "not-the-token")
			p.Unlock()
			done <- err
		}()
	}
	for i := 0; i < 8; i++ {
		<-done
	}

	if len(p.Members) != 1 {
		t.Fatalf("membership count changed: %d", len(p.Members))
	}
	if !p.Host().IsHost || p.Host().MemberId != host.MemberId {
		t.Fatalf("host ownership changed")
	}
	if p.Host().Token != host.Token {
		t.Fatalf("token changed under concurrent rejoin")
	}
}
