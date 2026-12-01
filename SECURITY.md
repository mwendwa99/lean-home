# Security

## Report a problem

Please don't open a public issue. Use
[GitHub's private report](https://github.com/mwendwa99/lean-home/security/advisories/new) instead. Include your TV model,
Android version and the steps. Only the latest release gets fixes.

## USB debugging

Lean Home needs *USB debugging* to stay on. On the TVs tested, that also opens port 5555 on your home network. A computer
still has to be accepted on the TV's screen first, so:

- Choose **Always allow** only for your own computer and for Lean Home (it shows as `lean-home@tv`).
- Refuse a request you didn't start. *Developer options → Revoke USB debugging authorizations* clears them all; Lean Home
  then asks again at the next switch.
- Never forward port 5555 on your router, and avoid shared networks.

## Keys

No key belongs in this repository. `config.properties` (TMDB key) and `leanhome.keystore` (signing key) are ignored by
git, and releases are built without a TMDB key (`release.sh` checks). An app you build with a key in `config.properties` has it inside: don't share it.
