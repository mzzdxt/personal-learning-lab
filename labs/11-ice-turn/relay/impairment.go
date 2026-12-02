package main

import (
	"encoding/json"
	"errors"
	"fmt"
	"log"
	"math/rand"
	"net"
	"os"
	"sync"
	"sync/atomic"
	"time"

	"github.com/pion/turn/v2"
)

type linkProfile struct {
	DelayMs     int     `json:"delay_ms"`
	JitterMs    int     `json:"jitter_ms"`
	LossPercent float64 `json:"loss_percent"`
}

func readProfile(file string) (linkProfile, error) {
	var profile linkProfile
	contents, err := os.ReadFile(file)
	if err != nil {
		return profile, err
	}
	if err := json.Unmarshal(contents, &profile); err != nil {
		return profile, err
	}
	if profile.DelayMs < 0 || profile.DelayMs > 1000 || profile.JitterMs < 0 ||
		profile.JitterMs > profile.DelayMs || profile.LossPercent < 0 || profile.LossPercent > 100 {
		return profile, fmt.Errorf("invalid delay, jitter or loss in %s", file)
	}
	return profile, nil
}

type relayShaper struct {
	turn.RelayAddressGenerator
	profile   atomic.Value
	forwarded atomic.Uint64
	dropped   atomic.Uint64
	overflow  atomic.Uint64
}

func (s *relayShaper) setProfile(profile linkProfile) {
	s.profile.Store(profile)
	log.Printf("profile delay_ms=%d jitter_ms=%d loss_percent=%.1f forwarded=%d random_drop=%d queue_drop=%d",
		profile.DelayMs, profile.JitterMs, profile.LossPercent,
		s.forwarded.Load(), s.dropped.Load(), s.overflow.Load())
}

func (s *relayShaper) watch(file string, current linkProfile, done <-chan struct{}) {
	tick := time.NewTicker(250 * time.Millisecond)
	defer tick.Stop()
	var lastError string
	for {
		select {
		case <-done:
			return
		case <-tick.C:
			profile, err := readProfile(file)
			if err != nil {
				if err.Error() != lastError {
					log.Printf("profile kept: %v", err)
					lastError = err.Error()
				}
				continue
			}
			lastError = ""
			if profile != current {
				s.setProfile(profile)
				current = profile
			}
		}
	}
}

func (s *relayShaper) AllocatePacketConn(network string, port int) (net.PacketConn, net.Addr, error) {
	conn, addr, err := s.RelayAddressGenerator.AllocatePacketConn(network, port)
	if err != nil {
		return nil, nil, err
	}
	return &shapedConn{
		PacketConn: conn,
		shaper:     s,
		pending:    make(chan struct{}, 256),
		closed:     make(chan struct{}),
	}, addr, nil
}

type shapedConn struct {
	net.PacketConn
	shaper  *relayShaper
	pending chan struct{}
	closed  chan struct{}
	once    sync.Once
}

func (c *shapedConn) WriteTo(p []byte, addr net.Addr) (int, error) {
	profile := c.shaper.profile.Load().(linkProfile)
	if profile.LossPercent > 0 && rand.Float64()*100 < profile.LossPercent {
		c.shaper.dropped.Add(1)
		return len(p), nil
	}
	delay := profile.DelayMs
	if profile.JitterMs > 0 {
		delay += rand.Intn(2*profile.JitterMs+1) - profile.JitterMs
	}
	if delay == 0 {
		return c.forward(p, addr)
	}
	select {
	case <-c.closed:
		return 0, net.ErrClosed
	case c.pending <- struct{}{}:
	default:
		c.shaper.overflow.Add(1)
		return len(p), nil
	}
	payload := append([]byte(nil), p...)
	time.AfterFunc(time.Duration(delay)*time.Millisecond, func() {
		defer func() { <-c.pending }()
		select {
		case <-c.closed:
			return
		default:
		}
		if _, err := c.forward(payload, addr); err != nil && !errors.Is(err, net.ErrClosed) {
			log.Printf("delayed datagram: %v", err)
		}
	})
	return len(p), nil
}

func (c *shapedConn) forward(p []byte, addr net.Addr) (int, error) {
	n, err := c.PacketConn.WriteTo(p, addr)
	if err == nil {
		c.shaper.forwarded.Add(1)
	}
	return n, err
}

func (c *shapedConn) Close() error {
	c.once.Do(func() { close(c.closed) })
	return c.PacketConn.Close()
}
