package main

import (
	"context"
	"log"
	"net"
	"net/http"
	"os"
	"time"

	"github.com/Alisher077s/dariq-android/backend/internal/config"
	"github.com/Alisher077s/dariq-android/backend/internal/profile"
)

func main() {
	ctx, cancel := context.WithTimeout(context.Background(), 15*time.Second)
	db, err := config.Database(ctx)
	cancel()
	if err != nil {
		log.Fatal("database unavailable: ", err)
	}
	defer db.Close()
	vault, err := config.Vault()
	if err != nil {
		log.Fatal(err)
	}
	api, err := profile.NewServer(&profile.Postgres{DB: db}, vault)
	if err != nil {
		log.Fatal(err)
	}
	addr := os.Getenv("DARIQ_LISTEN")
	if addr == "" {
		addr = "127.0.0.1:8080"
	}
	cert, key := os.Getenv("DARIQ_TLS_CERT"), os.Getenv("DARIQ_TLS_KEY")
	if (cert == "") != (key == "") {
		log.Fatal("both TLS certificate and key are required")
	}
	host, _, err := net.SplitHostPort(addr)
	if err != nil {
		log.Fatal("invalid listen address")
	}
	ip := net.ParseIP(host)
	loopback := host == "localhost" || (ip != nil && ip.IsLoopback())
	if cert == "" && !loopback && os.Getenv("DARIQ_BEHIND_TLS_PROXY") != "1" {
		log.Fatal("non-loopback HTTP requires a TLS reverse proxy")
	}
	srv := &http.Server{Addr: addr, Handler: api.Handler(), ReadHeaderTimeout: 5 * time.Second,
		ReadTimeout: 15 * time.Second, WriteTimeout: 30 * time.Second, IdleTimeout: 60 * time.Second, MaxHeaderBytes: 16 << 10}
	log.Print("DariQ API listening on ", addr)
	if cert != "" {
		err = srv.ListenAndServeTLS(cert, key)
	} else {
		err = srv.ListenAndServe()
	}
	if err != nil && err != http.ErrServerClosed {
		log.Fatal(err)
	}
}
