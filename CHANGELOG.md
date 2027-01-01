# Changelog

## 1.0.4 - 2027-01-01

- Fix `{displayname}` for another player so Velocity loads that player's RiveCore rank prefix, including when the target is online on another backend or offline and RiveCore can still resolve the UUID or username.
- Keep the raw username when the target is offline and no prefix can be resolved. Do not fall back to the command sender's prefix.

## 1.0.3 - 2027-01-01

- Fix `{displayname}` on admin commands such as `/ra info <player>` so it uses the requested player's username and that player's RiveCore rank prefix, not the command sender.
- Join the rank prefix and username with no space. `{username}` stays the raw requested name.

## 1.0.2 - 2027-01-01

- Copy the live `messages.yml` theme into the shipped defaults, fix the broken `admin.server-set` MiniMessage tag, and migrate unchanged earlier defaults without wiping custom edits.
- Add `{displayname}`: rank prefix from RiveCore plus the visible name. `{username}` stays the raw name. If RiveCore is missing, `{displayname}` falls back to the raw name.
- Resolve `{displayname}` on Paper through `ChatService` and `RankService`, then send it to Velocity over the signed `riveauth:main` plugin channel. RiveCore has no Velocity API.
- Complete every admin subcommand and sub-argument on Velocity and Paper. Player-name arguments list online players. Admin commands stay hidden from players without permission.

## 1.0.1 - 2027-01-01

- Kick premium Minecraft clients that join the cracked hostname with `premium.cracked-hostname`. `{discord}` is filled from `general.discord`.
- Keep `premium.protected` for cracked clients that try to use a reserved premium username.
- Replace shipped `messages.yml` defaults and migrate unchanged values from earlier defaults without wiping custom edits.
- Add missing message keys, including `premium.cracked-hostname`, on startup and `/ra reload`.

## 1.0.0 - 2026-12-31

- Show a customizable `premium.cracked-rejected` kick when a cracked client joins the premium hostname, instead of the vanilla Invalid session text.
- Hide `/riveauth` and its aliases from players who are not operators and lack an admin permission.
- Remove `/authhelp`.
- Improve MiniMessage command output and migrate unchanged `messages.yml` defaults without wiping custom edits.
- Initial release of RiveAuth for Minecraft 26.4.1, Paper and Velocity.
- Premium session authentication with permanent username reservation.
- Cracked registration, login, password changes and IP sessions.
- Ownership conflict recording and administrative resolution.
- Paper authentication restrictions and spawn handling.
- SQLite, MySQL and MariaDB storage with versioned schema.
