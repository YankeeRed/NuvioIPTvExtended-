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
- **Cloud: episodes are grouped.** Open a show in Library › Cloud and pick a season: each episode is one row, with every copy you have of it inside, instead of one long list of files.
  - Copies from different torrents are put together, the best quality first. An episode with one copy plays right away; one with several opens the list to pick from. Files whose name doesn't say which episode they are go under Other files.
- **Your cloud as a source.** When you pick a source for a movie or episode, copies already in your TorBox or Premiumize are listed first, under Your cloud, so you don't add the same show again.
  - Playing or downloading one uses the file you have and adds nothing. Autoplay, next episode and Smart downloads use them too, before another source of the same quality. Shows are matched by what the cloud screen found them to be, or by name; a film needs its year in the name. Turn it off in Settings › Connected Services › Your cloud in source lists.
- **Prefer season packs.** A new switch puts whole seasons before single episodes, so one add to TorBox covers the season. It's off until you turn it on in Settings › Connected Services › Season packs first.
  - It only changes the order among sources of the same quality, also when a source is picked for you. The source list's Filters and Smart downloads' Preferred sources have a Season pack option as well. It goes by the names the source gives, so a pack that doesn't say so isn't recognized.
