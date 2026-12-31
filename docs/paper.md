# Paper configuration

1. Install `RiveAuth-Paper.jar`.
2. Set `online-mode=false` in `server.properties`.
3. Enable Velocity modern forwarding.
4. Copy `network.shared-secret` from the Velocity RiveAuth config.
5. Join the auth server as an operator and run:
   - `/riveauth setspawn`
   - `/riveauth setafterspawn`
   - `/riveauth checksetup`

Until Velocity sends a signed authentication confirmation, Paper treats the player as unauthenticated and cancels movement, chat, commands, inventory use, damage and interaction.

If the shared secret is missing or a message fails verification, Paper fails closed.
