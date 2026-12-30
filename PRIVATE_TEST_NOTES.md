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
- **Fixed: "YouTube Music is temporarily limiting requests".** The last update asked YouTube about each of your liked songs separately, which was too much at once. Albums now fill in much faster and with far fewer requests.
  - 50 songs now go into one request, so 500 liked songs take about 10 requests in place of 500. Followed channels are looked up one every 10 seconds, at most 20 an hour, and not at all when you already have songs by them.
  - When YouTube Music still says no, these lookups stop for 6 hours, so search and playback aren't held up by them. Gemini's songs are looked up one by one, too.
