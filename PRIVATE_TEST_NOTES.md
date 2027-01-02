# Private test build notes

<!--
Private test notes: what's changed on dev since the last private test build (Build Private Test
App). Every change gets the same line here AND in TEST_NOTES.md. When the "What changed" box is
left empty, the private test build uses this list (headings with nothing under them are left out)
and then removes the lines it used, so the next one only shows what's new since. Typing in the box
uses the box instead and leaves this file alone.

How to write a change (the app shows it with a Simple / Advanced choice):
- **Short title.** What it means for the person using the app, in plain English.
  - Indented lines are the Advanced part: how it works, limits, what caused a bug.
Keep every item on one line.
-->

## Live TV

## Recordings

## Faster and lighter

## Sports

## Other

- **The episode you tapped stays in place.** Opening a show from Continue Watching now scrolls all the way to that episode, also when the rest of the page loads later.
  - The page could stop a little too low when what comes below the episode wasn't there yet.
- **Starfish on your TV.** The same app now also works on Google TV boxes such as the onn 4K Pro, with the remote. Every feature is there, because it is the same app.
  - It notices by itself that it is on a TV. Each update now has two files: "Starfish-Phone-arm64-v8a" for phones and "Starfish-TV-armeabi-v7a" for the onn box. The app's own updates pick the right one.
- **Made for the remote.** A bright frame shows what OK will press, and all sections are in a menu on the left.
  - In the player, left and right skip 10 seconds, and OK shows the buttons or takes "Skip intro". In Live TV, up and down change the channel. Back leaves the video, without the small window.
  - OK on a text box opens the keyboard. Back returns to what you had picked before.
- **A pointer for the rest.** Hold Back on the TV and move an arrow with the remote, for the few things made for a finger. Hold Back again to turn it off.

