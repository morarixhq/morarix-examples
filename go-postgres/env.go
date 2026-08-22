package main

import (
	"bufio"
	"os"
	"strings"
)

// loadDotEnv reads a KEY=VALUE file (the .env.morarix morarix up writes)
// into the process environment. Go has no built-in .env loading, so this
// is the equivalent of what dotenv does for Node or python-dotenv does for
// Python — the app stays otherwise unaware of Morarix.
func loadDotEnv(path string) error {
	f, err := os.Open(path)
	if err != nil {
		return err
	}
	defer f.Close()

	scanner := bufio.NewScanner(f)
	for scanner.Scan() {
		line := strings.TrimSpace(scanner.Text())
		if line == "" || strings.HasPrefix(line, "#") {
			continue
		}
		key, value, found := strings.Cut(line, "=")
		if !found {
			continue
		}
		os.Setenv(key, value)
	}
	return scanner.Err()
}
