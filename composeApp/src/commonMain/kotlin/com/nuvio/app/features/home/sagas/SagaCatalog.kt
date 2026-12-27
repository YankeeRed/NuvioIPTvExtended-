package com.nuvio.app.features.home.sagas

/**
 * The sagas, written out by hand: titles with the year they (or the show) began. No ids and no artwork,
 * those come from the user's own add-ons. A story order may only use stops of the release order.
 */
internal object SagaCatalog {
    private const val RELEASE = "Release order"
    private const val STORY = "Story order"
    private const val FILMS = "Films only"

    val all: List<Saga> by lazy {
        listOf(
            marvel(), starWars(), middleEarth(), wizardingWorld(), dc(), batman(), xMen(), spiderMan(), jurassic(), bond(),
            fast(), missionImpossible(), hungerGames(), dune(), pandora(), johnWick(), matrix(), alien(), predator(), apes(),
            starTrek(), monsterverse(), transformers(), terminator(), pirates(), indianaJones(), rocky(),
            conjuring(), saw(), scream(), westeros(), walkingDead(), breakingBad(), yellowstone(),
            benders(), dragonBall(), naruto(), demonSlayer(), heroAcademia(), fate(), evangelion(),
        )
    }

    /** By saga: the title whose logo is used, where none is called just like the saga. */
    val logoTitles: Map<String, String> = mapOf(
        "batman" to "Batman",
        "jurassic" to "Jurassic Park",
        "pandora" to "Avatar",
        "terminator" to "The Terminator",
        "benders" to "Avatar: The Last Airbender",
        "demonslayer" to "Demon Slayer: Kimetsu no Yaiba",
        "evangelion" to "Neon Genesis Evangelion",
    )

    fun byId(id: String): Saga? = all.firstOrNull { it.id == id }

    private fun marvel(): Saga {
        val release = sagaOrder(
            RELEASE,
            """
            # Phase One
            Iron Man (2008)
            The Incredible Hulk (2008)
            Iron Man 2 (2010)
            Thor (2011)
            Captain America: The First Avenger (2011)
            The Avengers / Marvel's The Avengers (2012)
            # Phase Two
            Iron Man 3 (2013)
            Thor: The Dark World (2013)
            Captain America: The Winter Soldier (2014)
            Guardians of the Galaxy (2014)
            Avengers: Age of Ultron (2015)
            Ant-Man (2015)
            # Phase Three
            Captain America: Civil War (2016)
            Doctor Strange (2016)
            Guardians of the Galaxy Vol. 2 (2017)
            Spider-Man: Homecoming (2017)
            Thor: Ragnarok (2017)
            Black Panther (2018)
            Avengers: Infinity War (2018)
            Ant-Man and the Wasp (2018)
            Captain Marvel (2019)
            Avengers: Endgame (2019)
            Spider-Man: Far From Home (2019)
            # Phase Four
            WandaVision (2021) show
            The Falcon and the Winter Soldier (2021) show
            Loki (2021) show S1
            Black Widow (2021)
            What If...? (2021) show S1
            Shang-Chi and the Legend of the Ten Rings (2021)
            Eternals (2021)
            Hawkeye (2021) show
            Spider-Man: No Way Home (2021)
            Moon Knight (2022) show
            Doctor Strange in the Multiverse of Madness (2022)
            Ms. Marvel (2022) show
            Thor: Love and Thunder (2022)
            She-Hulk: Attorney at Law (2022) show
            Werewolf by Night (2022)
            Black Panther: Wakanda Forever (2022)
            The Guardians of the Galaxy Holiday Special (2022)
            # Phase Five
            Ant-Man and the Wasp: Quantumania (2023)
            Guardians of the Galaxy Vol. 3 (2023)
            Secret Invasion (2023) show
            Loki (2021) show S2
            The Marvels (2023)
            What If...? (2021) show S2
            Echo (2024) show
            Deadpool & Wolverine (2024)
            Agatha All Along (2024) show
            What If...? (2021) show S3
            Captain America: Brave New World (2025)
            Daredevil: Born Again (2025) show S1
            Thunderbolts* / Thunderbolts (2025)
            Ironheart (2025) show
            # Phase Six
            The Fantastic Four: First Steps / Fantastic Four: First Steps (2025)
            Marvel Zombies (2025) show
            Wonder Man (2026) show
            Daredevil: Born Again (2025) show S2
            Spider-Man: Brand New Day (2026)
            VisionQuest / Vision Quest (2026) show
            Avengers: Doomsday (2026)
            """,
        )
        val story = sagaOrder(
            STORY,
            """
            # Before the Avengers
            Captain America: The First Avenger (2011)
            Captain Marvel (2019)
            Iron Man (2008)
            Iron Man 2 (2010)
            The Incredible Hulk (2008)
            Thor (2011)
            The Avengers / Marvel's The Avengers (2012)
            # The team
            Thor: The Dark World (2013)
            Iron Man 3 (2013)
            Captain America: The Winter Soldier (2014)
            Guardians of the Galaxy (2014)
            Guardians of the Galaxy Vol. 2 (2017)
            Avengers: Age of Ultron (2015)
            Ant-Man (2015)
            # Split up
            Captain America: Civil War (2016)
            Black Widow (2021)
            Black Panther (2018)
            Spider-Man: Homecoming (2017)
            Doctor Strange (2016)
            Thor: Ragnarok (2017)
            Ant-Man and the Wasp (2018)
            Avengers: Infinity War (2018)
            Avengers: Endgame (2019)
            # After the snap
            Loki (2021) show S1
            WandaVision (2021) show
            Shang-Chi and the Legend of the Ten Rings (2021)
            The Falcon and the Winter Soldier (2021) show
            Spider-Man: Far From Home (2019)
            Eternals (2021)
            Spider-Man: No Way Home (2021)
            Doctor Strange in the Multiverse of Madness (2022)
            Hawkeye (2021) show
            Moon Knight (2022) show
            Black Panther: Wakanda Forever (2022)
            Echo (2024) show
            She-Hulk: Attorney at Law (2022) show
            Ms. Marvel (2022) show
            Thor: Love and Thunder (2022)
            Ironheart (2025) show
            Werewolf by Night (2022)
            The Guardians of the Galaxy Holiday Special (2022)
            # Many worlds
            Ant-Man and the Wasp: Quantumania (2023)
            Guardians of the Galaxy Vol. 3 (2023)
            Secret Invasion (2023) show
            The Marvels (2023)
            Loki (2021) show S2
            Deadpool & Wolverine (2024)
            Agatha All Along (2024) show
            Daredevil: Born Again (2025) show S1
            Captain America: Brave New World (2025)
            Thunderbolts* / Thunderbolts (2025)
            The Fantastic Four: First Steps / Fantastic Four: First Steps (2025)
            Wonder Man (2026) show
            Daredevil: Born Again (2025) show S2
            Spider-Man: Brand New Day (2026)
            VisionQuest / Vision Quest (2026) show
            Avengers: Doomsday (2026)
            """,
        )
        return Saga("marvel", "Marvel Cinematic Universe", "MCU", 0xFFE5484D, listOf(release, story, release.filmsOnly()))
    }

    private fun starWars(): Saga {
        val release = sagaOrder(
            RELEASE,
            """
            # The first films
            Star Wars / Star Wars: Episode IV - A New Hope (1977)
            Star Wars: Episode V - The Empire Strikes Back / The Empire Strikes Back (1980)
            Star Wars: Episode VI - Return of the Jedi / Return of the Jedi (1983)
            # The prequels
            Star Wars: Episode I - The Phantom Menace (1999)
            Star Wars: Episode II - Attack of the Clones (2002)
            Star Wars: Episode III - Revenge of the Sith (2005)
            # Animated years
            Star Wars: The Clone Wars (2008)
            Star Wars: The Clone Wars (2008) show
            Star Wars Rebels (2014) show
            # The new films
            Star Wars: Episode VII - The Force Awakens / Star Wars: The Force Awakens (2015)
            Rogue One: A Star Wars Story / Rogue One (2016)
            Star Wars: Episode VIII - The Last Jedi / Star Wars: The Last Jedi (2017)
            Solo: A Star Wars Story (2018)
            Star Wars: Episode IX - The Rise of Skywalker / Star Wars: The Rise of Skywalker (2019)
            # The streaming years
            The Mandalorian (2019) show S1-2
            Star Wars: The Bad Batch (2021) show
            The Book of Boba Fett (2021) show
            Obi-Wan Kenobi (2022) show
            Andor / Star Wars: Andor (2022) show
            Star Wars: Tales of the Jedi (2022) show
            The Mandalorian (2019) show S3
            Ahsoka / Star Wars: Ahsoka (2023) show
            Star Wars: Tales of the Empire (2024) show
            The Acolyte / Star Wars: The Acolyte (2024) show
            Star Wars: Skeleton Crew / Skeleton Crew (2024) show
            Star Wars: Tales of the Underworld (2025) show
            Star Wars: Maul - Shadow Lord (2026) show
            The Mandalorian and Grogu / Star Wars: The Mandalorian and Grogu (2026)
            """,
        )
        val story = sagaOrder(
            STORY,
            """
            # Fall of the Jedi
            The Acolyte / Star Wars: The Acolyte (2024) show
            Star Wars: Episode I - The Phantom Menace (1999)
            Star Wars: Tales of the Jedi (2022) show
            Star Wars: Episode II - Attack of the Clones (2002)
            Star Wars: The Clone Wars (2008)
            Star Wars: The Clone Wars (2008) show
            Star Wars: Episode III - Revenge of the Sith (2005)
            # Under the Empire
            Star Wars: The Bad Batch (2021) show
            Star Wars: Maul - Shadow Lord (2026) show
            Solo: A Star Wars Story (2018)
            Obi-Wan Kenobi (2022) show
            Star Wars Rebels (2014) show
            Andor / Star Wars: Andor (2022) show
            Rogue One: A Star Wars Story / Rogue One (2016)
            # The Rebellion
            Star Wars / Star Wars: Episode IV - A New Hope (1977)
            Star Wars: Episode V - The Empire Strikes Back / The Empire Strikes Back (1980)
            Star Wars: Episode VI - Return of the Jedi / Return of the Jedi (1983)
            # The New Republic
            The Mandalorian (2019) show S1-2
            The Book of Boba Fett (2021) show
            The Mandalorian (2019) show S3
            Ahsoka / Star Wars: Ahsoka (2023) show
            Star Wars: Skeleton Crew / Skeleton Crew (2024) show
            The Mandalorian and Grogu / Star Wars: The Mandalorian and Grogu (2026)
            # The First Order
            Star Wars: Episode VII - The Force Awakens / Star Wars: The Force Awakens (2015)
            Star Wars: Episode VIII - The Last Jedi / Star Wars: The Last Jedi (2017)
            Star Wars: Episode IX - The Rise of Skywalker / Star Wars: The Rise of Skywalker (2019)
            """,
        )
        return Saga("starwars", "Star Wars", "SW", 0xFFE2B93B, listOf(release, story, release.filmsOnly()))
    }

    private fun middleEarth() = Saga(
        "middleearth", "Middle-earth", "ME", 0xFF7BA05B,
        listOf(
            sagaOrder(
                RELEASE,
                """
                # The Lord of the Rings
                The Lord of the Rings: The Fellowship of the Ring (2001)
                The Lord of the Rings: The Two Towers (2002)
                The Lord of the Rings: The Return of the King (2003)
                # The Hobbit
                The Hobbit: An Unexpected Journey (2012)
                The Hobbit: The Desolation of Smaug (2013)
                The Hobbit: The Battle of the Five Armies (2014)
                # Older tales
                The Lord of the Rings: The Rings of Power (2022) show
                The Lord of the Rings: The War of the Rohirrim (2024)
                """,
            ),
            sagaOrder(
                STORY,
                """
                # Second Age
                The Lord of the Rings: The Rings of Power (2022) show
                # Third Age
                The Lord of the Rings: The War of the Rohirrim (2024)
                The Hobbit: An Unexpected Journey (2012)
                The Hobbit: The Desolation of Smaug (2013)
                The Hobbit: The Battle of the Five Armies (2014)
                # War of the Ring
                The Lord of the Rings: The Fellowship of the Ring (2001)
                The Lord of the Rings: The Two Towers (2002)
                The Lord of the Rings: The Return of the King (2003)
                """,
            ),
        ),
    )

    private const val POTTER = """
        # Harry Potter
        Harry Potter and the Sorcerer's Stone / Harry Potter and the Philosopher's Stone (2001)
        Harry Potter and the Chamber of Secrets (2002)
        Harry Potter and the Prisoner of Azkaban (2004)
        Harry Potter and the Goblet of Fire (2005)
        Harry Potter and the Order of the Phoenix (2007)
        Harry Potter and the Half-Blood Prince (2009)
        Harry Potter and the Deathly Hallows: Part 1 (2010)
        Harry Potter and the Deathly Hallows: Part 2 (2011)
    """
    private const val BEASTS = """
        # Fantastic Beasts
        Fantastic Beasts and Where to Find Them (2016)
        Fantastic Beasts: The Crimes of Grindelwald (2018)
        Fantastic Beasts: The Secrets of Dumbledore (2022)
    """

    private fun wizardingWorld() = Saga(
        "wizarding", "Wizarding World", "WW", 0xFF9C6ADE,
        listOf(sagaOrder(RELEASE, POTTER + BEASTS), sagaOrder(STORY, BEASTS + POTTER)),
    )

    private fun dc() = Saga(
        "dc", "DC Universe", "DC", 0xFF3E8EF7,
        listOf(
            sagaOrder(
                RELEASE,
                """
                # The first universe
                Man of Steel (2013)
                Batman v Superman: Dawn of Justice (2016)
                Suicide Squad (2016)
                Wonder Woman (2017)
                Justice League (2017)
                Aquaman (2018)
                Shazam! (2019)
                Birds of Prey / Birds of Prey (and the Fantabulous Emancipation of One Harley Quinn) (2020)
                Wonder Woman 1984 (2020)
                Zack Snyder's Justice League (2021)
                The Suicide Squad (2021)
                Peacemaker (2022) show S1
                Black Adam (2022)
                Shazam! Fury of the Gods (2023)
                The Flash (2023)
                Blue Beetle (2023)
                Aquaman and the Lost Kingdom (2023)
                # The new universe
                Creature Commandos (2024) show
                Superman (2025)
                Peacemaker (2022) show S2
                Supergirl (2026)
                Lanterns (2026) show
                """,
            ),
        ),
    )

    private fun batman() = Saga(
        "batman", "Batman on film", "BAT", 0xFF8A93A6,
        listOf(
            sagaOrder(
                RELEASE,
                """
                # The first four
                Batman (1989)
                Batman Returns (1992)
                Batman Forever (1995)
                Batman & Robin (1997)
                # The Dark Knight
                Batman Begins (2005)
                The Dark Knight (2008)
                The Dark Knight Rises (2012)
                # The Batman
                The Batman (2022)
                The Penguin (2024) show
                """,
            ),
        ),
    )

    private fun xMen() = Saga(
        "xmen", "X-Men", "X", 0xFFF0C419,
        listOf(
            sagaOrder(
                RELEASE,
                """
                # The first films
                X-Men (2000)
                X2 / X2: X-Men United (2003)
                X-Men: The Last Stand (2006)
                X-Men Origins: Wolverine (2009)
                # New class
                X-Men: First Class (2011)
                The Wolverine (2013)
                X-Men: Days of Future Past (2014)
                Deadpool (2016)
                X-Men: Apocalypse (2016)
                Logan (2017)
                Deadpool 2 (2018)
                Dark Phoenix / X-Men: Dark Phoenix (2019)
                The New Mutants (2020)
                Deadpool & Wolverine (2024)
                # Animated
                X-Men / X-Men: The Animated Series (1992) show
                X-Men '97 (2024) show
                """,
            ),
            sagaOrder(
                STORY,
                """
                # Young mutants
                X-Men: First Class (2011)
                X-Men: Days of Future Past (2014)
                X-Men Origins: Wolverine (2009)
                X-Men: Apocalypse (2016)
                Dark Phoenix / X-Men: Dark Phoenix (2019)
                # The school
                X-Men (2000)
                X2 / X2: X-Men United (2003)
                X-Men: The Last Stand (2006)
                The Wolverine (2013)
                # Later on
                Deadpool (2016)
                Deadpool 2 (2018)
                The New Mutants (2020)
                Logan (2017)
                Deadpool & Wolverine (2024)
                """,
            ),
        ),
    )

    private fun spiderMan() = Saga(
        "spiderman", "Spider-Man", "SPI", 0xFFD9363E,
        listOf(
            sagaOrder(
                RELEASE,
                """
                # The first trilogy
                Spider-Man (2002)
                Spider-Man 2 (2004)
                Spider-Man 3 (2007)
                # The Amazing Spider-Man
                The Amazing Spider-Man (2012)
                The Amazing Spider-Man 2 (2014)
                # With the Avengers
                Spider-Man: Homecoming (2017)
                Spider-Man: Far From Home (2019)
                Spider-Man: No Way Home (2021)
                Spider-Man: Brand New Day (2026)
                # Animated
                Spider-Man: Into the Spider-Verse (2018)
                Spider-Man: Across the Spider-Verse (2023)
                """,
            ),
        ),
    )

    private fun jurassic() = Saga(
        "jurassic", "Jurassic Park & World", "JP", 0xFFD98032,
        listOf(
            sagaOrder(
                RELEASE,
                """
                # The park
                Jurassic Park (1993)
                The Lost World: Jurassic Park (1997)
                Jurassic Park III (2001)
                # The world
                Jurassic World (2015)
                Jurassic World: Fallen Kingdom (2018)
                Jurassic World: Camp Cretaceous / Jurassic World Camp Cretaceous (2020) show
                Jurassic World Dominion (2022)
                Jurassic World: Chaos Theory (2024) show
                Jurassic World Rebirth (2025)
                """,
            ),
        ),
    )

    private fun bond() = Saga(
        "bond", "James Bond", "007", 0xFFB59A5B,
        listOf(
            sagaOrder(
                RELEASE,
                """
                # Sean Connery & George Lazenby
                Dr. No (1962)
                From Russia with Love (1963)
                Goldfinger (1964)
                Thunderball (1965)
                You Only Live Twice (1967)
                On Her Majesty's Secret Service (1969)
                Diamonds Are Forever (1971)
                # Roger Moore
                Live and Let Die (1973)
                The Man with the Golden Gun (1974)
                The Spy Who Loved Me (1977)
                Moonraker (1979)
                For Your Eyes Only (1981)
                Octopussy (1983)
                A View to a Kill (1985)
                # Timothy Dalton
                The Living Daylights (1987)
                Licence to Kill / License to Kill (1989)
                # Pierce Brosnan
                GoldenEye (1995)
                Tomorrow Never Dies (1997)
                The World Is Not Enough (1999)
                Die Another Day (2002)
                # Daniel Craig
                Casino Royale (2006)
                Quantum of Solace (2008)
                Skyfall (2012)
                Spectre (2015)
                No Time to Die (2021)
                """,
            ),
        ),
    )

    private fun fast() = Saga(
        "fast", "Fast & Furious", "F&F", 0xFF2FB5C7,
        listOf(
            sagaOrder(
                RELEASE,
                """
                # Street racing
                The Fast and the Furious (2001)
                2 Fast 2 Furious (2003)
                The Fast and the Furious: Tokyo Drift (2006)
                # The family
                Fast & Furious (2009)
                Fast Five (2011)
                Fast & Furious 6 (2013)
                Furious 7 (2015)
                The Fate of the Furious (2017)
                Fast & Furious Presents: Hobbs & Shaw (2019)
                F9: The Fast Saga / F9 (2021)
                Fast X (2023)
                """,
            ),
            sagaOrder(
                STORY,
                """
                # Before Tokyo
                The Fast and the Furious (2001)
                2 Fast 2 Furious (2003)
                Fast & Furious (2009)
                Fast Five (2011)
                Fast & Furious 6 (2013)
                # From Tokyo on
                The Fast and the Furious: Tokyo Drift (2006)
                Furious 7 (2015)
                The Fate of the Furious (2017)
                Fast & Furious Presents: Hobbs & Shaw (2019)
                F9: The Fast Saga / F9 (2021)
                Fast X (2023)
                """,
            ),
        ),
    )

    private fun missionImpossible() = Saga(
        "mission", "Mission: Impossible", "M:I", 0xFFC0504D,
        listOf(
            sagaOrder(
                RELEASE,
                """
                # First missions
                Mission: Impossible (1996)
                Mission: Impossible II / Mission: Impossible 2 (2000)
                Mission: Impossible III (2006)
                # The team
                Mission: Impossible - Ghost Protocol (2011)
                Mission: Impossible - Rogue Nation (2015)
                Mission: Impossible - Fallout (2018)
                # The Reckoning
                Mission: Impossible - Dead Reckoning Part One / Mission: Impossible - Dead Reckoning (2023)
                Mission: Impossible - The Final Reckoning (2025)
                """,
            ),
        ),
    )

    private const val KATNISS = """
        # Katniss
        The Hunger Games (2012)
        The Hunger Games: Catching Fire (2013)
        The Hunger Games: Mockingjay - Part 1 (2014)
        The Hunger Games: Mockingjay - Part 2 (2015)
    """
    private const val OLD_GAMES = """
        # Before Katniss
        The Hunger Games: The Ballad of Songbirds & Snakes (2023)
        The Hunger Games: Sunrise on the Reaping (2026)
    """

    private fun hungerGames() = Saga(
        "hungergames", "The Hunger Games", "HG", 0xFFE8743B,
        listOf(sagaOrder(RELEASE, KATNISS + OLD_GAMES), sagaOrder(STORY, OLD_GAMES + KATNISS)),
    )

    private fun dune() = Saga(
        "dune", "Dune", "DUN", 0xFFC98B4B,
        listOf(
            sagaOrder(
                RELEASE,
                """
                # Arrakis
                Dune / Dune: Part One (2021)
                Dune: Part Two (2024)
                Dune: Prophecy (2024) show
                Dune: Part Three (2026)
                """,
            ),
            sagaOrder(
                STORY,
                """
                # 10,000 years earlier
                Dune: Prophecy (2024) show
                # Paul Atreides
                Dune / Dune: Part One (2021)
                Dune: Part Two (2024)
                Dune: Part Three (2026)
                """,
            ),
        ),
    )

    private fun pandora() = Saga(
        "pandora", "Avatar: Pandora", "PAN", 0xFF2AA8E0,
        listOf(
            sagaOrder(
                RELEASE,
                """
                # Pandora
                Avatar (2009)
                Avatar: The Way of Water (2022)
                Avatar: Fire and Ash (2025)
                """,
            ),
        ),
    )

    private fun johnWick() = Saga(
        "johnwick", "John Wick", "JW", 0xFF6C7BD9,
        listOf(
            sagaOrder(
                RELEASE,
                """
                # John Wick
                John Wick (2014)
                John Wick: Chapter 2 (2017)
                John Wick: Chapter 3 - Parabellum (2019)
                John Wick: Chapter 4 (2023)
                # His world
                The Continental: From the World of John Wick / The Continental (2023) show
                Ballerina / From the World of John Wick: Ballerina (2025)
                """,
            ),
            sagaOrder(
                STORY,
                """
                # The hotel
                The Continental: From the World of John Wick / The Continental (2023) show
                # Back in business
                John Wick (2014)
                John Wick: Chapter 2 (2017)
                John Wick: Chapter 3 - Parabellum (2019)
                Ballerina / From the World of John Wick: Ballerina (2025)
                John Wick: Chapter 4 (2023)
                """,
            ),
        ),
    )

    private fun matrix() = Saga(
        "matrix", "The Matrix", "MTX", 0xFF35B36B,
        listOf(
            sagaOrder(
                RELEASE,
                """
                # The Matrix
                The Matrix (1999)
                The Matrix Reloaded (2003)
                The Animatrix (2003)
                The Matrix Revolutions (2003)
                The Matrix Resurrections (2021)
                """,
            ),
        ),
    )

    private fun alien() = Saga(
        "alien", "Alien", "ALN", 0xFF6FB98F,
        listOf(
            sagaOrder(
                RELEASE,
                """
                # Ripley
                Alien (1979)
                Aliens (1986)
                Alien 3 / Alien³ (1992)
                Alien Resurrection / Alien: Resurrection (1997)
                # Beginnings
                Prometheus (2012)
                Alien: Covenant (2017)
                Alien: Romulus (2024)
                Alien: Earth (2025) show
                """,
            ),
            sagaOrder(
                STORY,
                """
                # Beginnings
                Prometheus (2012)
                Alien: Covenant (2017)
                Alien: Earth (2025) show
                # Ripley
                Alien (1979)
                Alien: Romulus (2024)
                Aliens (1986)
                Alien 3 / Alien³ (1992)
                Alien Resurrection / Alien: Resurrection (1997)
                """,
            ),
        ),
    )

    private fun predator() = Saga(
        "predator", "Predator", "PRD", 0xFF9AA63A,
        listOf(
            sagaOrder(
                RELEASE,
                """
                # First hunts
                Predator (1987)
                Predator 2 (1990)
                AVP: Alien vs. Predator / Alien vs. Predator (2004)
                Aliens vs. Predator: Requiem / AVPR: Aliens vs Predator - Requiem (2007)
                Predators (2010)
                The Predator (2018)
                # New hunts
                Prey (2022)
                Predator: Killer of Killers (2025)
                Predator: Badlands (2025)
                """,
            ),
        ),
    )

    private fun apes() = Saga(
        "apes", "Planet of the Apes", "APE", 0xFFB07A4F,
        listOf(
            sagaOrder(
                RELEASE,
                """
                # The first five
                Planet of the Apes (1968)
                Beneath the Planet of the Apes (1970)
                Escape from the Planet of the Apes (1971)
                Conquest of the Planet of the Apes (1972)
                Battle for the Planet of the Apes (1973)
                # On its own
                Planet of the Apes (2001)
                # Caesar and after
                Rise of the Planet of the Apes (2011)
                Dawn of the Planet of the Apes (2014)
                War for the Planet of the Apes (2017)
                Kingdom of the Planet of the Apes (2024)
                """,
            ),
        ),
    )

    private fun starTrek(): Saga {
        val release = sagaOrder(
            RELEASE,
            """
            # Kirk and Spock
            Star Trek / Star Trek: The Original Series (1966) show
            Star Trek: The Animated Series (1973) show
            Star Trek: The Motion Picture (1979)
            Star Trek II: The Wrath of Khan (1982)
            Star Trek III: The Search for Spock (1984)
            Star Trek IV: The Voyage Home (1986)
            Star Trek V: The Final Frontier (1989)
            Star Trek VI: The Undiscovered Country (1991)
            # The next generation
            Star Trek: The Next Generation (1987) show
            Star Trek: Deep Space Nine (1993) show
            Star Trek: Voyager (1995) show
            Star Trek: Generations / Star Trek Generations (1994)
            Star Trek: First Contact (1996)
            Star Trek: Insurrection (1998)
            Star Trek: Enterprise (2001) show
            Star Trek: Nemesis (2002)
            # The new crew
            Star Trek (2009)
            Star Trek Into Darkness (2013)
            Star Trek Beyond (2016)
            # The streaming years
            Star Trek: Discovery (2017) show
            Star Trek: Picard (2020) show
            Star Trek: Lower Decks (2020) show
            Star Trek: Prodigy (2021) show
            Star Trek: Strange New Worlds (2022) show
            Star Trek: Section 31 (2025)
            Star Trek: Starfleet Academy (2026) show
            """,
        )
        return Saga("startrek", "Star Trek", "ST", 0xFF4F7FD6, listOf(release, release.filmsOnly()))
    }

    private fun monsterverse() = Saga(
        "monsterverse", "MonsterVerse", "MV", 0xFF3AA17E,
        listOf(
            sagaOrder(
                RELEASE,
                """
                # Titans
                Godzilla (2014)
                Kong: Skull Island (2017)
                Godzilla: King of the Monsters (2019)
                Godzilla vs. Kong (2021)
                Skull Island (2023) show
                Monarch: Legacy of Monsters (2023) show
                Godzilla x Kong: The New Empire (2024)
                """,
            ),
            sagaOrder(
                STORY,
                """
                # Skull Island
                Kong: Skull Island (2017)
                Skull Island (2023) show
                # Titans awake
                Godzilla (2014)
                Monarch: Legacy of Monsters (2023) show
                Godzilla: King of the Monsters (2019)
                Godzilla vs. Kong (2021)
                Godzilla x Kong: The New Empire (2024)
                """,
            ),
        ),
    )

    private fun transformers() = Saga(
        "transformers", "Transformers", "TF", 0xFF5C8DD6,
        listOf(
            sagaOrder(
                RELEASE,
                """
                # The first five
                Transformers (2007)
                Transformers: Revenge of the Fallen (2009)
                Transformers: Dark of the Moon (2011)
                Transformers: Age of Extinction (2014)
                Transformers: The Last Knight (2017)
                # Starting over
                Bumblebee (2018)
                Transformers: Rise of the Beasts (2023)
                Transformers One (2024)
                """,
            ),
        ),
    )

    private fun terminator() = Saga(
        "terminator", "Terminator", "T", 0xFFB4545C,
        listOf(
            sagaOrder(
                RELEASE,
                """
                # Sarah Connor
                The Terminator (1984)
                Terminator 2: Judgment Day (1991)
                # Other futures
                Terminator 3: Rise of the Machines (2003)
                Terminator: The Sarah Connor Chronicles (2008) show
                Terminator Salvation (2009)
                Terminator Genisys (2015)
                Terminator: Dark Fate (2019)
                Terminator Zero (2024) show
                """,
            ),
        ),
    )

    private fun pirates() = Saga(
        "pirates", "Pirates of the Caribbean", "PC", 0xFF4AA3A2,
        listOf(
            sagaOrder(
                RELEASE,
                """
                # The Black Pearl
                Pirates of the Caribbean: The Curse of the Black Pearl (2003)
                Pirates of the Caribbean: Dead Man's Chest (2006)
                Pirates of the Caribbean: At World's End (2007)
                # New waters
                Pirates of the Caribbean: On Stranger Tides (2011)
                Pirates of the Caribbean: Dead Men Tell No Tales (2017)
                """,
            ),
        ),
    )

    private fun indianaJones() = Saga(
        "indiana", "Indiana Jones", "IJ", 0xFFB8823A,
        listOf(
            sagaOrder(
                RELEASE,
                """
                # Indiana Jones
                Raiders of the Lost Ark / Indiana Jones and the Raiders of the Lost Ark (1981)
                Indiana Jones and the Temple of Doom (1984)
                Indiana Jones and the Last Crusade (1989)
                Indiana Jones and the Kingdom of the Crystal Skull (2008)
                Indiana Jones and the Dial of Destiny (2023)
                """,
            ),
            sagaOrder(
                STORY,
                """
                # Indiana Jones
                Indiana Jones and the Temple of Doom (1984)
                Raiders of the Lost Ark / Indiana Jones and the Raiders of the Lost Ark (1981)
                Indiana Jones and the Last Crusade (1989)
                Indiana Jones and the Kingdom of the Crystal Skull (2008)
                Indiana Jones and the Dial of Destiny (2023)
                """,
            ),
        ),
    )

    private fun rocky() = Saga(
        "rocky", "Rocky & Creed", "KO", 0xFFD65A4A,
        listOf(
            sagaOrder(
                RELEASE,
                """
                # Rocky
                Rocky (1976)
                Rocky II (1979)
                Rocky III (1982)
                Rocky IV (1985)
                Rocky V (1990)
                Rocky Balboa (2006)
                # Creed
                Creed (2015)
                Creed II (2018)
                Creed III (2023)
                """,
            ),
        ),
    )

    private fun conjuring() = Saga(
        "conjuring", "The Conjuring", "CON", 0xFF8C6BB1,
        listOf(
            sagaOrder(
                RELEASE,
                """
                # First cases
                The Conjuring (2013)
                Annabelle (2014)
                The Conjuring 2 (2016)
                Annabelle: Creation (2017)
                The Nun (2018)
                # Later cases
                The Curse of La Llorona (2019)
                Annabelle Comes Home (2019)
                The Conjuring: The Devil Made Me Do It (2021)
                The Nun II (2023)
                The Conjuring: Last Rites (2025)
                """,
            ),
            sagaOrder(
                STORY,
                """
                # Before the Warrens
                The Nun (2018)
                Annabelle: Creation (2017)
                The Nun II (2023)
                Annabelle (2014)
                # The Warrens
                The Conjuring (2013)
                Annabelle Comes Home (2019)
                The Curse of La Llorona (2019)
                The Conjuring 2 (2016)
                The Conjuring: The Devil Made Me Do It (2021)
                The Conjuring: Last Rites (2025)
                """,
            ),
        ),
    )

    private fun saw() = Saga(
        "saw", "Saw", "SAW", 0xFFA8454B,
        listOf(
            sagaOrder(
                RELEASE,
                """
                # The first games
                Saw (2004)
                Saw II (2005)
                Saw III (2006)
                Saw IV (2007)
                Saw V (2008)
                Saw VI (2009)
                Saw 3D / Saw 3D: The Final Chapter (2010)
                # New games
                Jigsaw (2017)
                Spiral: From the Book of Saw / Spiral (2021)
                Saw X (2023)
                """,
            ),
            sagaOrder(
                STORY,
                """
                # Jigsaw
                Saw (2004)
                Saw X (2023)
                Saw II (2005)
                Saw III (2006)
                Saw IV (2007)
                # His followers
                Saw V (2008)
                Saw VI (2009)
                Saw 3D / Saw 3D: The Final Chapter (2010)
                Jigsaw (2017)
                Spiral: From the Book of Saw / Spiral (2021)
                """,
            ),
        ),
    )

    private fun scream() = Saga(
        "scream", "Scream", "SCR", 0xFF9BA7B4,
        listOf(
            sagaOrder(
                RELEASE,
                """
                # Woodsboro
                Scream (1996)
                Scream 2 (1997)
                Scream 3 (2000)
                Scream 4 (2011)
                # New faces
                Scream (2022)
                Scream VI (2023)
                Scream 7 (2026)
                """,
            ),
        ),
    )

    private fun westeros() = Saga(
        "westeros", "Westeros", "GOT", 0xFF7F9BB3,
        listOf(
            sagaOrder(
                RELEASE,
                """
                # The Seven Kingdoms
                Game of Thrones (2011) show
                House of the Dragon (2022) show
                A Knight of the Seven Kingdoms (2026) show
                """,
            ),
            sagaOrder(
                STORY,
                """
                # The dragons
                House of the Dragon (2022) show
                A Knight of the Seven Kingdoms (2026) show
                # The iron throne
                Game of Thrones (2011) show
                """,
            ),
        ),
    )

    private fun walkingDead() = Saga(
        "walkingdead", "The Walking Dead", "TWD", 0xFF8D9B5E,
        listOf(
            sagaOrder(
                RELEASE,
                """
                # The first shows
                The Walking Dead (2010) show
                Fear the Walking Dead (2015) show
                The Walking Dead: World Beyond (2020) show
                Tales of the Walking Dead (2022) show
                # What came after
                The Walking Dead: Dead City (2023) show
                The Walking Dead: Daryl Dixon (2023) show
                The Walking Dead: The Ones Who Live (2024) show
                """,
            ),
        ),
    )

    private fun breakingBad() = Saga(
        "breakingbad", "Breaking Bad", "BB", 0xFF5FA35A,
        listOf(
            sagaOrder(
                RELEASE,
                """
                # Albuquerque
                Breaking Bad (2008) show
                Better Call Saul (2015) show
                El Camino: A Breaking Bad Movie / El Camino (2019)
                """,
            ),
            sagaOrder(
                STORY,
                """
                # Albuquerque
                Better Call Saul (2015) show
                Breaking Bad (2008) show
                El Camino: A Breaking Bad Movie / El Camino (2019)
                """,
            ),
        ),
    )

    private fun yellowstone() = Saga(
        "yellowstone", "Yellowstone", "YS", 0xFFAD7B52,
        listOf(
            sagaOrder(
                RELEASE,
                """
                # The Duttons
                Yellowstone (2018) show
                1883 (2021) show
                1923 (2022) show
                """,
            ),
            sagaOrder(
                STORY,
                """
                # The Duttons
                1883 (2021) show
                1923 (2022) show
                Yellowstone (2018) show
                """,
            ),
        ),
    )

    private fun benders() = Saga(
        "benders", "Avatar: The Four Nations", "ATLA", 0xFF38A3C9,
        listOf(
            sagaOrder(
                RELEASE,
                """
                # Animated
                Avatar: The Last Airbender (2005) show
                The Legend of Korra / Avatar: The Legend of Korra (2012) show
                # Live action
                The Last Airbender (2010)
                Avatar: The Last Airbender (2024) show
                """,
            ),
        ),
    )

    private fun dragonBall() = Saga(
        "dragonball", "Dragon Ball", "DB", 0xFFF08A24,
        listOf(
            sagaOrder(
                RELEASE,
                """
                # The first shows
                Dragon Ball (1986) show
                Dragon Ball Z (1989) show
                Dragon Ball GT (1996) show
                # Super
                Dragon Ball Z: Battle of Gods (2013)
                Dragon Ball Z: Resurrection 'F' (2015)
                Dragon Ball Super (2015) show
                Dragon Ball Super: Broly (2018)
                Dragon Ball Super: Super Hero (2022)
                Dragon Ball Daima (2024) show
                """,
            ),
            sagaOrder(
                STORY,
                """
                # Growing up
                Dragon Ball (1986) show
                Dragon Ball Z (1989) show
                # After Buu
                Dragon Ball Daima (2024) show
                Dragon Ball Super (2015) show
                Dragon Ball Super: Broly (2018)
                Dragon Ball Super: Super Hero (2022)
                """,
            ),
        ),
    )

    private fun naruto() = Saga(
        "naruto", "Naruto", "NAR", 0xFFF2A03D,
        listOf(
            sagaOrder(
                RELEASE,
                """
                # Naruto
                Naruto (2002) show
                Naruto: Shippuden / Naruto Shippuden (2007) show
                The Last: Naruto the Movie (2014)
                # Boruto
                Boruto: Naruto the Movie (2015)
                Boruto: Naruto Next Generations (2017) show
                """,
            ),
        ),
    )

    private fun demonSlayer() = Saga(
        "demonslayer", "Demon Slayer", "DS", 0xFF3FA796,
        listOf(
            sagaOrder(
                RELEASE,
                """
                # Tanjiro sets out
                Demon Slayer: Kimetsu no Yaiba (2019) show S1
                Demon Slayer: Kimetsu no Yaiba - The Movie: Mugen Train / Demon Slayer the Movie: Mugen Train / Demon Slayer -Kimetsu no Yaiba- The Movie: Mugen Train (2020)
                # The Hashira
                Demon Slayer: Kimetsu no Yaiba (2019) show S2+
                # The last battle
                Demon Slayer: Kimetsu no Yaiba Infinity Castle / Demon Slayer: Kimetsu no Yaiba - The Movie: Infinity Castle (2025)
                """,
            ),
        ),
    )

    private fun heroAcademia() = Saga(
        "heroacademia", "My Hero Academia", "MHA", 0xFF55B76A,
        listOf(
            sagaOrder(
                RELEASE,
                """
                # First year at U.A.
                My Hero Academia (2016) show S1-3
                My Hero Academia: Two Heroes (2018)
                My Hero Academia (2016) show S4
                My Hero Academia: Heroes Rising (2019)
                My Hero Academia (2016) show S5
                My Hero Academia: World Heroes' Mission (2021)
                # The war
                My Hero Academia (2016) show S6-7
                My Hero Academia: You're Next (2024)
                My Hero Academia (2016) show S8+
                # On the side
                My Hero Academia: Vigilantes (2025) show
                """,
            ),
        ),
    )

    /** Zero tells what the other stories keep hidden, so the order without spoilers comes first. */
    private fun fate() = Saga(
        "fate", "Fate", "FATE", 0xFFC2556B,
        listOf(
            sagaOrder(
                "No spoilers",
                """
                # The three routes
                Fate/stay night (2006) show
                Fate/stay night: Unlimited Blade Works (2014) show
                Fate/stay night: Heaven's Feel I. Presage Flower (2017)
                Fate/stay night: Heaven's Feel II. Lost Butterfly (2019)
                Fate/stay night: Heaven's Feel III. Spring Song (2020)
                # Ten years earlier
                Fate/Zero (2011) show
                # Between the wars
                Lord El-Melloi II's Case Files {Rail Zeppelin} Grace note / Lord El-Melloi II's Case Files (2019) show
                # Other Grail Wars
                Fate/Apocrypha (2017) show
                Fate/Extra Last Encore (2018) show
                Fate/strange Fake (2024) show
                # Illya as a magical girl
                Fate/kaleid liner Prisma Illya (2013) show
                Fate/kaleid liner Prisma Illya: Vow in the Snow / Fate/kaleid liner Prisma Illya the Movie: Vow in the Snow / Fate/kaleid liner Prisma Illya: Oath Under Snow (2017)
                Fate/kaleid liner Prisma Illya: Licht - The Nameless Girl / Fate/kaleid liner Prisma Illya: Licht Nameless Girl (2021)
                # Fate/Grand Order
                Fate/Grand Order: First Order (2016)
                Fate/Grand Order: Moonlight/Lostroom (2017)
                Fate/Grand Order the Movie: Divine Realm of the Round Table: Camelot Wandering; Agateram / Fate/Grand Order: Camelot - Wandering; Agateram (2020)
                Fate/Grand Order the Movie: Divine Realm of the Round Table: Camelot Paladin; Agateram / Fate/Grand Order: Camelot - Paladin; Agateram (2021)
                Fate/Grand Order Absolute Demonic Front: Babylonia / Fate/Grand Order: Absolute Demonic Front - Babylonia (2019) show
                Fate/Grand Order Final Singularity - Grand Temple of Time: Solomon / Fate/Grand Order: Final Singularity - The Grand Temple of Time: Solomon (2021)
                # For laughs
                Carnival Phantasm (2011) show
                Today's Menu for the Emiya Family (2018) show
                # Told shorter
                Fate/stay night: Unlimited Blade Works (2010)
                """,
            ),
            sagaOrder(
                RELEASE,
                """
                # The first Grail Wars
                Fate/stay night (2006) show
                Fate/stay night: Unlimited Blade Works (2010)
                Carnival Phantasm (2011) show
                Fate/Zero (2011) show
                # Magical girls and new routes
                Fate/kaleid liner Prisma Illya (2013) show
                Fate/stay night: Unlimited Blade Works (2014) show
                # Everywhere at once
                Fate/Grand Order: First Order (2016)
                Fate/Apocrypha (2017) show
                Fate/kaleid liner Prisma Illya: Vow in the Snow / Fate/kaleid liner Prisma Illya the Movie: Vow in the Snow / Fate/kaleid liner Prisma Illya: Oath Under Snow (2017)
                Fate/stay night: Heaven's Feel I. Presage Flower (2017)
                Fate/Grand Order: Moonlight/Lostroom (2017)
                Today's Menu for the Emiya Family (2018) show
                Fate/Extra Last Encore (2018) show
                # Bigger wars
                Fate/stay night: Heaven's Feel II. Lost Butterfly (2019)
                Lord El-Melloi II's Case Files {Rail Zeppelin} Grace note / Lord El-Melloi II's Case Files (2019) show
                Fate/Grand Order Absolute Demonic Front: Babylonia / Fate/Grand Order: Absolute Demonic Front - Babylonia (2019) show
                Fate/stay night: Heaven's Feel III. Spring Song (2020)
                Fate/Grand Order the Movie: Divine Realm of the Round Table: Camelot Wandering; Agateram / Fate/Grand Order: Camelot - Wandering; Agateram (2020)
                Fate/Grand Order the Movie: Divine Realm of the Round Table: Camelot Paladin; Agateram / Fate/Grand Order: Camelot - Paladin; Agateram (2021)
                Fate/Grand Order Final Singularity - Grand Temple of Time: Solomon / Fate/Grand Order: Final Singularity - The Grand Temple of Time: Solomon (2021)
                Fate/kaleid liner Prisma Illya: Licht - The Nameless Girl / Fate/kaleid liner Prisma Illya: Licht Nameless Girl (2021)
                Fate/strange Fake (2024) show
                """,
            ),
            sagaOrder(
                STORY,
                """
                # Ten years earlier
                Fate/Zero (2011) show
                # Between the wars
                Lord El-Melloi II's Case Files {Rail Zeppelin} Grace note / Lord El-Melloi II's Case Files (2019) show
                # Three ways it went
                Fate/stay night (2006) show
                Fate/stay night: Unlimited Blade Works (2014) show
                Fate/stay night: Heaven's Feel I. Presage Flower (2017)
                Fate/stay night: Heaven's Feel II. Lost Butterfly (2019)
                Fate/stay night: Heaven's Feel III. Spring Song (2020)
                """,
            ),
        ),
    )

    private fun evangelion() = Saga(
        "evangelion", "Evangelion", "EVA", 0xFF8E63C7,
        listOf(
            sagaOrder(
                RELEASE,
                """
                # The first story
                Neon Genesis Evangelion (1995) show
                Neon Genesis Evangelion: The End of Evangelion / The End of Evangelion (1997)
                # Told again
                Evangelion: 1.0 You Are (Not) Alone (2007)
                Evangelion: 2.0 You Can (Not) Advance (2009)
                Evangelion: 3.0 You Can (Not) Redo (2012)
                Evangelion: 3.0+1.0 Thrice Upon a Time / Evangelion: 3.0+1.01 Thrice Upon a Time (2021)
                """,
            ),
        ),
    )

    private fun SagaOrder.filmsOnly() = SagaOrder(
        FILMS,
        parts.mapNotNull { part -> part.copy(stops = part.stops.filterNot { it.isShow }).takeIf { it.stops.isNotEmpty() } },
    )
}
