# Hey

Private two-person Android voice calls. Kotlin, native WebRTC and a microphone foreground service. Android 8+. No browser client.

## Deployment

- Use the contents of server/ at the HTTPS document root of amirspel.ir. Retain the hidden directories and files. Retire any previous web client under /hey/. Merge existing Digital Asset Links records if necessary.
- Use PHP 8.2+ with a writable temporary directory and file locking. Do not cache POST requests. Invites use https://amirspel.ir/hey/?join= followed by a random room ID. Old fragment links are accepted too. Keep query strings out of access logs and analytics. The /hey/index.html fallback and /hey/.htaccess must be deployed together. The landing page only opens the app or copies the link. Direct Android links require the signing certificate in /.well-known/assetlinks.json. Share the URL as plain text to Hey if an in-app browser captures the tap.
- The server exchanges connection details and live network metrics, not audio. It does not authenticate device identities. Treat invitations as bearer secrets. Protect the endpoint with hosting rate limits. Optional TURN REST credentials use HEY_TURN_URLS (comma-separated) and HEY_TURN_SECRET on the server only. Use quotas before enabling paid relays.
- A push to main runs the signed release workflow. Download one APK (ARM64, ARMv7 or Universal) from the latest GitHub Release or the Hey-Android workflow artifact. Choose Universal if unsure. Tap the signal icon for host ping and packet loss. Keep the signing key private and backed up. HEY_KEY contains the base64 PKCS12 keystore (alias hey), HEY_PASS the password. Replacing it breaks upgrade compatibility and requires updating assetlinks.json.
- Run python3 tests/check_server.py for PHP integration tests. Manually run Android call test in Actions for a two-app emulator smoke test with disposable debug packages and local signaling. Check microphone quality, notification controls and screen-off operation on two physical devices.
