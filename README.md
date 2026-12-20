# Hey

Native Android one-to-one WebRTC calls with a four-digit code, optional video, Android Telecom controls and an offline self-test. Both phones need Hey 2 or later. Android 8+.

## Installation

1. Use the Android installers from [Releases](https://github.com/AMIRspel/hey-voice-chat/releases). Choose ARM64 for recent phones or Universal if unsure.
2. On the server, create the directory public_html/hey in the document root of amirspel.ir. Retire the previous Hey backend, including its old .htaccess. Upload only server/hey/index.php to public_html/hey/index.php. Do not copy anything to the domain root. No database or app-link verification is needed.
3. Enable HTTPS and PHP 8.2+ with a writable private temporary directory and file locking. Allow JSON POSTs without caching, challenges or redirects. GET https://amirspel.ir/hey/index.php should return JSON with version 2 and ready true.
4. Choose **Create call** on one phone and **Join call** on the other. Enter all four digits, including any leading zero. The first guest consumes the code. Tap the mic to speak and the camera to send video.

## Privacy and operation

- Anyone with the code can join first. Share it privately. Short codes cannot verify identity. Both users start muted with cameras off. An unclaimed code expires after 10 minutes. A connected call can last up to 24 hours. An inactive room expires after 30 minutes. Temporary state is cleaned up when calls end and new calls are created.
- Requests to join are limited to 10 per minute per IP, creation to 12. Under shared carrier NAT multiple devices may share that budget. An independent random session identifier and per-device tokens are required for signaling. The server stores signaling messages and call metrics, not media.
- Optional TURN REST settings use HEY_TURN_URLS (comma-separated) and HEY_TURN_SECRET on the server. Limit relay usage before enabling paid services.
- Run python3 tests/check_server.py to check the PHP backend. The Android call test workflow uses a temporary local server with two isolated debug apps. Release builds on main require HEY_KEY (base64 PKCS12, alias hey) and HEY_PASS in repository secrets. Keep these private for upgrade compatibility.
