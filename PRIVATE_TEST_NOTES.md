# Private test build notes

<!--
Private test notes: what's changed on dev since the last private test build (Build Private Test
App). Every change gets the same line here AND in TEST_NOTES.md. When the "What changed" box is
left empty, the private test build uses this list (headings with nothing under them are left out)
and then removes the lines it used, so the next one only shows what's new since. Typing in the box
uses the box instead and leaves this file alone.
-->

## Live TV
- Move several channels or groups at once (Discord #233): in Manage, long-press to select more than one, then drag any of them to move them all. Back clears the selection. To test: a few favorites that aren't next to each other, groups, and dragging the same one twice in a row.
- A failed update no longer replaces your saved channel list with a broken one (bArKEr).
- If a different account signs in on this phone, the app asks before syncing instead of mixing the two setups. Please try it if two people share a device.

## Recordings


## Faster and lighter


## Sports
- Pick Your Teams lists every league, including the ones without teams: Boxing, UFC, Formula 1, MotoGP, Darts, Snooker, WWE and more (Discord #254, #256). Pressing and holding a league in Edit League List can now follow it. To test: follow and unfollow Boxing from both places, and search for a team.

## Other
- Fixed: On Demand on the phone couldn't download its genre list, so sorting movies and shows into genres could be slow or incomplete. Please open On Demand and check that genres fill in.
- On Demand keeps your saved titles and categories when the provider sends a bad reply (bArKEr).
- Music add-ons now play on the phone's speaker and Bluetooth instead of falling back to YouTube (bArKEr). A song an add-on doesn't have can take up to 6 seconds to start.
- Home's Live TV rows have a switch to hide channel numbers (the row's own options).
- Settings › Downloads has a switch to hide Download in the ⋮ menu on movie and show pages.
