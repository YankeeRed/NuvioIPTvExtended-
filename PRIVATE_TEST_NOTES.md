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
- **Trakt can be connected.** Connect Trakt in Settings > Tracking works now. With it come Trakt's own recommendations, ratings and reviews on film and show pages.
  - Earlier builds had no Trakt app ID in them, so the button was greyed out. Simkl and MDBList still have none.
  - Everyone signs in with their own Trakt account. The app ID gives nobody access to another person's account.
- **Sagas with posters and logos.** The cards in the Sagas row now show posters, starting with your next stop, and the franchise's logo where there is one. The logo is also at the top of a saga's page.
  - Posters come from your add-ons or TMDB and appear as you scroll to a card. After that they are remembered.
  - There is no single logo for some franchises, like Marvel or James Bond. Those keep their sign and name.
- **More Like This without an account.** Films and shows now get recommendations at the bottom even if you have no Trakt account. A saga's page ends with them too.
  - Until now the row needed Trakt, Simkl or TMDB (which is off at first). Without them, it now shows titles from your add-ons' catalogs that share the most genres and come from around the same time.
  - Trakt, Simkl or TMDB recommendations are still used when they are set up, and are a closer match. If Trakt or Simkl has nothing for a title, the next source is tried.
  - It needs an add-on with catalogs sorted by genre, like Cinemeta.
  - For a saga, recommendations for titles from its beginning, middle and end are mixed, without the titles of the saga itself.
