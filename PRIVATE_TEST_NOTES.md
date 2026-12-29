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
- **Upcoming on Home now matches the Calendar.** Both show the same day for an episode, and shows from your Calendar no longer need their bell on to appear in Upcoming.
  - Home used the dates from your add-ons, while the Calendar uses TV listings. For example, Dexter: Resurrection was 5 days away on Home but on January 1 in the Calendar. Home now takes the Calendar's date when both have the episode, and the add-on's date only when the Calendar doesn't have it.
  - Upcoming still lists only the next episode of each show, and only episodes: movies and games stay on the Calendar page. A show you took off the Calendar is left out here too.
  - The Calendar's dates are now looked up shortly after Home opens, so right after an update the row can change once.
- **Older cartoons no longer get mixed into a saga of a shared universe.** A saga made from "Avengers: Doomsday" is meant to be the Marvel Cinematic Universe, without separate Avengers cartoons from 1999 or 2006.
  - Gemini is now told to leave out what has the same heroes but no part in that universe. To get them anyway, write it in the wishes when making the saga, like "also the cartoons".
- **More titles in sagas are found.** "Ultimate Avengers II" and "Avengers Assemble" were marked as not found, because sites can list them as "Ultimate Avengers 2" and "Marvel's Avengers Assemble".
  - Roman numbers from II to IX now count the same as digits, and "Marvel's" in front of a name doesn't matter. Titles that weren't found before are looked up again by themselves.
- **Making the same saga twice should give nearly the same list.** "Avengers: Doomsday" is now meant to bring the whole Marvel universe, not once all of it and once only the six Avengers films.
  - Google's quick model was busy the second time, so its other model answered, and that one took "everything around it" to be only what is called Avengers. The question now says that a film from a shared universe stands for all of it.
  - A busy quick model gets a third try after 10 seconds before the other one is asked. Gemini is also told to answer the same question the same way, but it can still differ by a title or two.
  - It is asked to go through the years up to today once more, because the newest films and series were missing, and to put specials behind the film they follow.
- **"The Fantastic Four: First Steps" is found in sagas.** Some sites write it "The Fantastic 4", and a number written as a word now counts the same as the digit.
  - Titles that weren't found before are looked up again by themselves.
