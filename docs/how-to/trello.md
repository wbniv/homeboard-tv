# Trello board on Home

**Not yet ready for live setup.** The widget code and phone setup page are under development. The HTTPS setup page must be hosted and a Homeboard Trello application registered before the QR code can complete authorization. Physical TV/phone acceptance remains outstanding.

Add **Home settings → Widgets / Restore → Add widget → Trello board**. Short OK opens the expanded board; hold OK gives Configure, Move, Resize and Delete. Back and **Restore dashboard** return to the same Home page and widget position. In the board view, select a list, move to a card, and press OK for its complete description and due time. Refresh retrieves a new snapshot. A failed refresh keeps the last successful board, labeled with its last-update time or authorization problem; a failed load is not an empty board.

For phone setup, hold OK on the widget, choose **Configure**, and scan the TV's short-lived QR code. On the HTTPS page, sign in to Trello and approve read access, then choose a board or enter its URL. Confirm the board name on the TV. No API key or token needs to be entered using the TV remote. The Trello authorization permits reading boards accessible to the account, although Homeboard displays only the chosen board. The authorization remains active until revoked in Trello's account settings. Treat an active QR code as private and don't share it.

To stop displaying the board and remove its locally saved data and credentials, hold OK → **Configure → Disconnect and remove saved board**, then confirm. This removes Homeboard's local copy; revoke the Homeboard TV authorization separately in Trello account settings to end its permission there. Removing the widget alone keeps its connection for re-adding.

The direct phone-to-TV handoff is designed for Android Chrome and requires both devices on the same network and the browser's local-network permission. A controlled Chromium fixture has passed; an actual phone has not yet been verified. A WebKit fixture blocked the direct connection; a secure fallback is not implemented. See the [implementation plan](../plans/2026-11-23-trello-board-widget.md) for current status and limits.
