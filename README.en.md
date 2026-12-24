# DurePhone

An experimental, self-hosted Android screen-sharing room for small teams. Up to three Windows clients can join a session on a private LAN. The Android owner approves each viewer. Only one approved operator holds the controls at a time. The interface is in Korean.

[Release files](https://github.com/zkdzhznwld-has/durephone/releases/tag/v0.1.0-alpha.1) · [Korean instructions](README.md) · [Source builds](BUILD.md)

[Try the handoff in your browser](https://zkdzhznwld-has.github.io/durephone/try/#en) without connecting a device. If you have two Windows PCs, please [report how far you get with the actual practice order](https://github.com/zkdzhznwld-has/durephone/discussions/1). Do not post screenshots, codes or invitations.

1. Install `durephone.apk` on an authorized ARM64 Android 14+ test phone. Connect it and the Windows x64 clients to the same private Wi-Fi.
2. Tap **새 팀 열기** to create a temporary team. Send the copied invitation privately. Run the extracted Windows executable and keep its console open. Enter a display name and invitation in the local browser.
3. Compare the six-digit number on the phone and the computer. Approve **보기만 허용** for viewing or **보기와 조작 허용** to enable a control request.
4. Select **연습 주문 열기**. On the PC, claim control with **조작 시작**, click the practice button, then use **조작권 반납** to release it. On the phone, exit practice and use **팀 닫기** to end the room.
5. The trial confirmed practice mode on one Galaxy S22+ and three client processes on one PC. Other apps, Android MediaProjection and Accessibility gesture dispatch are experimental and have not been validated on a physical device. Keep tests to synthetic data. Do not share login, payment or personal screens. Never post invitations or local URLs.

Rust implements the session server, permissions, client and encrypted transport. Java handles Android lifecycle, UI and device APIs. The browser is a local UI. The phone hosts the team without an additional server. See [safety notes](SECURITY.md).
