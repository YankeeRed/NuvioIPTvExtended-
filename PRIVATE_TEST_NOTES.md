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
- **A new look for Curio.** Every mood has its own colour, and the page takes on the colour of the one you pick. The first picks are big cards you swipe through, and you can love, like or hide one with a single tap.
  - The other moods follow as rows further down, without repeating a title that is already on the page. "See all" switches to that mood. Holding a poster still opens the full rating window.
- **Roll the dice asks one question at a time.** Pick films or series, a mood and a length, or skip ahead with "Roll now". Every answer shows how many titles fit. Then the die rolls through the covers.
  - Genre and decade are under "More filters". Tap an answer on the last page to change only that one.
- **Watch stats for Curio.** A level with ranks to reach, your watch time split into films and series for 7 days, 30 days or all time, and what your time is made of by genre. Tap a genre for your titles in it, or to roll one like it.
  - Open it from the Curio page. It counts what Insights counts, per profile. "7 days" and "30 days" only know what the player on this phone timed; "All time" also counts titles marked as watched.
  - Every minute is a point and every finished film or episode adds 20. What Curio learned about you moved here from the bottom of its page.
- **Season 3 of KonoSuba is really found now.** Gemini also writes later seasons as just a number, like "KonoSuba 3" or "Overlord II". Those are now recognised as seasons too.
  - The previous update only knew "S3" and "Season 3". A number only counts as a season when the same show is in the list without it, so "Mob Psycho 100" stays as it is.
  - Lists you saved earlier are fixed when you open the app.
- **Find season pack.** On a show's "Choose episodes to download" page there is now a Find season pack button under the seasons. It looks for the whole season as one download, even when TorBox doesn't have it yet, and lists what it finds with size and quality. Pick one, and "Add and download" saves the season to your phone by itself once TorBox has it.
  - It searches your add-ons and, if you set up Prowlarr or Jackett, your torrent sites. Packs marked "Ready in TorBox" are there at once; the others can take TorBox minutes to hours.
  - "Add to TorBox" only puts the pack in your cloud, without saving it to the phone.
  - Episodes you already have in Downloads are skipped. The download comes from TorBox, not from other people's phones or computers, and follows your Wi-Fi and mobile data choice.
  - With the app closed, TorBox is asked about every 15 minutes. A pack that names no season is only offered for season 1, and an add-on's pack can only be listed when the add-on says which torrent it is.
