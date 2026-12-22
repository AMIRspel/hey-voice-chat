# Hey

Native Android one-to-one WebRTC calls with a four-digit code, optional video, Android Telecom controls and an offline self-test. Install Hey 3 on both phones. Android 8+.

## Installation

1. Use the Android installers from [Releases](https://github.com/AMIRspel/hey-voice-chat/releases). Choose ARM64 for recent phones or Universal if unsure.
2. On the server, create the directory public_html/hey in the document root of amirspel.ir. Retire the previous Hey backend, including its old .htaccess. Upload only server/hey/index.php to public_html/hey/index.php. Do not copy anything to the domain root. No database or app-link verification is needed.
3. Enable HTTPS and PHP 8.2+ with a writable private temporary directory and file locking. Allow JSON POSTs without caching, challenges or redirects. GET https://amirspel.ir/hey/index.php should return JSON with version 3 and ready true.
4. Choose **Create call** on one phone and **Join call** on the other. Enter all four digits, including any leading zero. The first guest consumes the code. Tap the mic to speak and the camera to send video.

## Privacy and operation

- Anyone with the code can join first. Share it privately. Short codes cannot verify identity. Both users start muted with cameras off. An unclaimed code expires after 10 minutes. A connected call can last up to 24 hours. An inactive room expires after 30 minutes. Temporary state is cleaned up when calls end and new calls are created.
- Requests to join are limited to 10 per minute per IP, creation to 12. Under shared carrier NAT multiple devices may share that budget. An independent random session identifier and per-device tokens are required for signaling. The server stores signaling messages and call metrics, not media.
- Optional TURN REST settings use HEY_TURN_URLS (comma-separated) and HEY_TURN_SECRET on the server. Limit relay usage before enabling paid services.
- Run python3 tests/check_server.py to check the PHP backend. The Android call test workflow uses a temporary local server with two isolated debug apps. Release builds on main require HEY_KEY (base64 PKCS12, alias hey) and HEY_PASS in repository secrets. Keep these private for upgrade compatibility.

## Voice recovery

Upgrade public_html/hey/index.php first. The PHP endpoint accepts older single-message clients as well as retry-safe batches. Version 3 clients also retain a legacy mode for a version 2 backend. Keep the existing PHP temporary directory during an upgrade.

Tap **?** before making a call to select Smart (default, 40 kbps ceiling) or Stable (24 kbps ceiling). Under sustained poor conditions the sender can lower its ceiling to 22 or 18 kbps respectively. WebRTC chooses the actual bitrate. Native NetEq and Opus handle playout and error concealment. Buffered is the mean time samples waited in the jitter buffer. Concealed is the percentage of incoming samples synthesized by the receiver during the last measurement interval. Neither metric indicates why the network lost data.

During a live call the app samples audio counters separately from signaling. It watches for a stopped microphone callback, stalled playback, and missing inbound packets while the peer reports an active sender. Recovery attempts are rate limited. A transient host failure permits an existing media connection to continue. An expired or explicitly closed room ends the call. A direct path still depends on both networks.
