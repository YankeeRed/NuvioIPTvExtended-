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
- **Season 3 of KonoSuba is really found now.** Gemini also writes later seasons as just a number, like "KonoSuba 3" or "Overlord II". Those are now recognised as seasons too.
  - The previous update only knew "S3" and "Season 3". A number only counts as a season when the same show is in the list without it, so "Mob Psycho 100" stays as it is.
  - Lists you saved earlier are fixed when you open the app.
- **Find season pack.** On a show's "Choose episodes to download" page there is now a Find season pack button under the seasons. It looks for the whole season as one download, even when TorBox doesn't have it yet, and lists what it finds with size and quality. Pick one, and "Add and download" saves the season to your phone by itself once TorBox has it.
  - It searches your add-ons and, if you set up Prowlarr or Jackett, your torrent sites. Packs marked "Ready in TorBox" are there at once; the others can take TorBox minutes to hours.
  - "Add to TorBox" only puts the pack in your cloud, without saving it to the phone.
  - Episodes you already have in Downloads are skipped. The download comes from TorBox, not from other people's phones or computers, and follows your Wi-Fi and mobile data choice.
  - With the app closed, TorBox is asked about every 15 minutes. A pack that names no season is only offered for season 1, and an add-on's pack can only be listed when the add-on says which torrent it is.
