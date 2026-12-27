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
- **Curio: what to watch next.** A new page under More picks films, shows and anime you will probably like, from what you watched and how you rated it. Choose a mood like Cozy or Mind-bending, or see only anime.
  - It needs a free TMDB API key. The page asks for it the first time, shows where to get one, and checks it. The first round takes a few minutes and several hundred requests to TMDB, so Wi-Fi is best. After that the picks are renewed daily, and after you watch or rate something, while the app is open and nothing is playing.
  - The picking happens on your phone with fixed rules, no AI service. TMDB is asked about single titles; your history isn't sent as a list. Anything watched with Private Viewing on is not used.
  - Tap ⋮ on a pick to rate it or see why it was picked. If Trakt is connected, its recommendations are used too.
  - You can move Curio into the menu bar in Settings › Menu & Features. The engine comes from Nuvio One by zoga2o3-ops and contributors.
- **Roll the dice.** Can't decide? Answer up to five quick questions on the Curio page (or none) and get one random pick that still fits your taste.
  - Only well-rated titles you haven't watched can come up, and nothing comes up twice while the app stays open.
- **How was it?** After a film or the last episode of a season, Curio asks if you loved it, liked it, or it wasn't for you. Your answers steer the picks.
  - It starts once you have opened Curio, comes after you leave the player, and asks once per film or season. You can switch it off in Curio's settings (⚙).
  - You can also hold any poster and choose Rate for Curio. "Not for me" keeps a title out of Curio for good, until you remove the rating in Curio's settings.
  - Using your Trakt ratings, or sending yours to Trakt, are two separate switches there. Both are off.
- **Curio rows on Home.** Show your favorite moods as rows on Home, like Funny movies or Anime. They are off until you pick some in Curio's settings (⚙).
  - A row shows up to 15 titles. A row with nothing in it stays hidden.
