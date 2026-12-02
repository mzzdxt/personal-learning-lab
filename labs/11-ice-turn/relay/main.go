// Run an authenticated TURN relay for two peers using the same relay host.
package main

import (
	"flag"
	"log"
	"net"
	"os"
	"os/signal"
	"syscall"

	"github.com/pion/turn/v2"
)

func main() {
	listen := flag.String("listen", "", "TURN listen address on the development machine")
	transport := flag.String("transport", "tcp", "TURN client transport: tcp or udp")
	relay := flag.String("relay-ip", "", "development machine IPv4 address for relay allocations")
	profile := flag.String("profile", "", "optional JSON file for simulating conditions on relay UDP traffic")
	flag.Parse()

	ip := net.ParseIP(*relay).To4()
	user := os.Getenv("MEDIA_LAB_TURN_USER")
	if user == "" {
		user = "media-lab"
	}
	password := os.Getenv("MEDIA_LAB_TURN_PASSWORD")
	if *listen == "" || ip == nil || password == "" {
		log.Fatal("set -listen, -relay-ip and MEDIA_LAB_TURN_PASSWORD")
	}
	const realm = "android-media-lab"
	key := turn.GenerateAuthKey(user, realm, password)
	var generator turn.RelayAddressGenerator = &turn.RelayAddressGeneratorStatic{RelayAddress: ip, Address: ip.String()}
	done := make(chan struct{})
	if *profile != "" {
		shaper := &relayShaper{RelayAddressGenerator: generator}
		initial, err := readProfile(*profile)
		if err != nil {
			log.Fatal(err)
		}
		shaper.setProfile(initial)
		go shaper.watch(*profile, initial, done)
		generator = shaper
	}
	allowPeer := func(_ net.Addr, peerIP net.IP) bool {
		return ip.Equal(peerIP)
	}
	config := turn.ServerConfig{
		Realm: realm,
		AuthHandler: func(username, requestRealm string, _ net.Addr) ([]byte, bool) {
			if username != user || requestRealm != realm {
				return nil, false
			}
			return key, true
		},
	}
	switch *transport {
	case "tcp":
		listener, err := net.Listen("tcp4", *listen)
		if err != nil {
			log.Fatal(err)
		}
		config.ListenerConfigs = []turn.ListenerConfig{{
			Listener: listener, RelayAddressGenerator: generator, PermissionHandler: allowPeer,
		}}
	case "udp":
		conn, err := net.ListenPacket("udp4", *listen)
		if err != nil {
			log.Fatal(err)
		}
		config.PacketConnConfigs = []turn.PacketConnConfig{{
			PacketConn: conn, RelayAddressGenerator: generator, PermissionHandler: allowPeer,
		}}
	default:
		log.Fatal("transport must be tcp or udp")
	}
	server, err := turn.NewServer(config)
	if err != nil {
		log.Fatal(err)
	}
	log.Printf("turn_listener=%s transport=%s relay_ip=%s", *listen, *transport, ip)

	stop := make(chan os.Signal, 1)
	signal.Notify(stop, os.Interrupt, syscall.SIGTERM)
	<-stop
	close(done)
	if err := server.Close(); err != nil {
		log.Print(err)
	}
}
