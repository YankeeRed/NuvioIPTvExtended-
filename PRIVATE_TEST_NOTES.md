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
- **Creating a saga goes on in the background.** You can use another app or page while Gemini works, then come back to the finished list.
  - Leaving the app used to cut the connection, which showed as a Gemini error. The app now asks Android to let it finish, and asks Gemini again by itself if the connection was cut anyway.
  - If Android closes the app completely, the search still has to be started again.
- **Later seasons are found in sagas.** A season Gemini wrote into the title, like "KonoSuba S3", is now recognised as season 3 of that show.
  - The app was looking for a show called exactly that, so it said "Not found". Sagas you already saved are fixed too, as long as the show itself is in the list.
  - A show with later seasons further down now says which seasons it stands for, like "Seasons 1–2". That makes the order readable: seasons 1 and 2, the film, the spin-off, then season 3.
  - Gemini is also told to put prequels first in story order, and never to write a season into a title.
- **Choose which sagas are on Home.** Hold down a saga and tap Take off Home, or tap Choose sagas at the start of the row to check only the ones you want.
  - Uncheck all clears the row in one go. The list is also in the Home settings, below Sagas on Home, and each profile has its own choice.
  - Nothing is deleted: check a saga again to bring it back. Your own sagas can be taken off the same way.
