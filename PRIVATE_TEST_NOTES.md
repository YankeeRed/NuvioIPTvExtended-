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
- **Clearer names in sagas.** Long names now start with the part that differs, like "Season 3" or "Legend of Crimson", so the rows of a saga no longer look the same.
  - Only names too long for the list are changed. Tap a title in a saga to see its full name.
  - Later seasons no longer show the year the show began.
- **Create with Gemini gives up less easily.** If Gemini's first model is too slow, the app now tries another one. If it still fails, it shows what went wrong.
  - It used to stop at the first connection problem and always say that Gemini couldn't be reached.
  - Invisible characters that came along when copying the key are removed. They could make every request fail.
- **Suggestions when you create a saga.** Type a name and matching films and shows appear with their posters. Tap one to fill in its full name.
  - They come from your add-ons, or TMDB when those find nothing. You can ignore them: a franchise name that is no title itself works too.
- **Gemini key check.** When you save a Gemini key, the app asks Google right away if it works, and tells you.
  - A key Google refuses isn't saved. If Google can't be reached, the key is saved and the app says it couldn't be checked.
  - The check only asks for Google's list of models. Nothing about you or your sagas is sent.
