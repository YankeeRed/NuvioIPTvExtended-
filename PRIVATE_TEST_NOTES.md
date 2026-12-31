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

- **One row per channel when you search.** With Group duplicate channels on, searching the guide or Live TV shows each channel once as well. Its other copies are under Backups in the player.
  - The switch is in Settings › Live TV › Channel display. It worked on the lists but not on search results. Channels with different names, like a 24/7 channel of one show, stay apart.
- **The language filter understands country tags.** Pick English in the guide's Channel filters and channels tagged with another country ("DE: Cartoon Network", or a group called "ES | Kids") are gone.
  - It only read a language that was written out, so nearly every channel counted as unknown. It now looks at the country in the channel's name, its group and its guide id.
  - A channel that says nothing about its country stays unless you turn off Include channels with unknown language. A country is a good guess, not a promise: a channel from Canada shows under English and French.
