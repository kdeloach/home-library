package com.kdeloach.homelibrary.debug

import com.kdeloach.homelibrary.data.Category

/** One sample item: a title, plus the author (or artist) and year for books and music, or the sub-tag for other items. */
data class SampleItem(val title: String, val year: Int? = null, val author: String? = null, val subTag: String? = null)

/**
 * The developer options' test fixtures. Each set's barcodes start with
 * [SAMPLE_BARCODE_PREFIX] and its own [code], so "Remove samples" clears them all.
 * Movie, book, music and game artwork isn't included; it's looked up as covers come into view.
 * Other items are tagged [tag] › their [SampleItem.subTag], to exercise nested tags.
 */
enum class SampleSet(val label: String, val category: Category, val code: String, val tag: String?) {
    Movies("movies", Category.Movie, "", null),
    Books("books", Category.Book, "B", null),
    Music("music", Category.Music, "M", null),
    Games("games", Category.Game, "G", null),
    Household("household objects", Category.Misc, "H", "Household"),
    ComputerParts("computer parts", Category.Misc, "C", "Computer parts"),
    ;

    val items: List<SampleItem>
        get() = when (this) {
            Movies -> SampleMovies.all.map { (title, year) -> SampleItem(title, year) }
            Books -> SampleBooks.all
            Music -> SampleMusic.all
            Games -> SampleGames.all
            Household -> SampleHousehold.all
            ComputerParts -> SampleComputerParts.all
        }

    fun barcode(index: Int): String = sampleBarcode(index, code)
}

fun sampleBarcode(index: Int, code: String): String =
    SAMPLE_BARCODE_PREFIX + code + (index + 1).toString().padStart(3, '0')

/** 50 well-known albums (title, artist, release year). */
object SampleMusic {
    private fun a(title: String, artist: String, year: Int) = SampleItem(title, year, artist)

    val all: List<SampleItem> = listOf(
        a("Abbey Road", "The Beatles", 1969), a("Sgt. Pepper's Lonely Hearts Club Band", "The Beatles", 1967),
        a("The Dark Side of the Moon", "Pink Floyd", 1973), a("Wish You Were Here", "Pink Floyd", 1975),
        a("Thriller", "Michael Jackson", 1982), a("Rumours", "Fleetwood Mac", 1977),
        a("Back in Black", "AC/DC", 1980), a("Led Zeppelin IV", "Led Zeppelin", 1971),
        a("Nevermind", "Nirvana", 1991), a("OK Computer", "Radiohead", 1997),
        a("Kid A", "Radiohead", 2000), a("Pet Sounds", "The Beach Boys", 1966),
        a("Highway 61 Revisited", "Bob Dylan", 1965), a("Blood on the Tracks", "Bob Dylan", 1975),
        a("What's Going On", "Marvin Gaye", 1971), a("Songs in the Key of Life", "Stevie Wonder", 1976),
        a("Kind of Blue", "Miles Davis", 1959), a("A Love Supreme", "John Coltrane", 1965),
        a("Purple Rain", "Prince", 1984), a("Born to Run", "Bruce Springsteen", 1975),
        a("The Joshua Tree", "U2", 1987), a("London Calling", "The Clash", 1979),
        a("Hotel California", "Eagles", 1976), a("Appetite for Destruction", "Guns N' Roses", 1987),
        a("Master of Puppets", "Metallica", 1986), a("Metallica", "Metallica", 1991),
        a("Ten", "Pearl Jam", 1991), a("Blue", "Joni Mitchell", 1971),
        a("Tapestry", "Carole King", 1971), a("The Miseducation of Lauryn Hill", "Lauryn Hill", 1998),
        a("Illmatic", "Nas", 1994), a("To Pimp a Butterfly", "Kendrick Lamar", 2015),
        a("good kid, m.A.A.d city", "Kendrick Lamar", 2012), a("My Beautiful Dark Twisted Fantasy", "Kanye West", 2010),
        a("Lemonade", "Beyoncé", 2016), a("21", "Adele", 2011),
        a("1989", "Taylor Swift", 2014), a("Folklore", "Taylor Swift", 2020),
        a("Random Access Memories", "Daft Punk", 2013), a("Discovery", "Daft Punk", 2001),
        a("The Velvet Underground & Nico", "The Velvet Underground", 1967), a("Are You Experienced", "The Jimi Hendrix Experience", 1967),
        a("Exile on Main St.", "The Rolling Stones", 1972), a("The Rise and Fall of Ziggy Stardust", "David Bowie", 1972),
        a("Graceland", "Paul Simon", 1986), a("Doolittle", "Pixies", 1989),
        a("In Rainbows", "Radiohead", 2007), a("Funeral", "Arcade Fire", 2004),
        a("Is This It", "The Strokes", 2001), a("Back to Black", "Amy Winehouse", 2006),
    )
}

/** 50 well-known video games (title, release year). */
object SampleGames {
    private fun g(title: String, year: Int) = SampleItem(title, year)

    val all: List<SampleItem> = listOf(
        g("The Legend of Zelda: Breath of the Wild", 2017), g("The Legend of Zelda: Tears of the Kingdom", 2023),
        g("The Legend of Zelda: Ocarina of Time", 1998), g("Super Mario Odyssey", 2017),
        g("Super Mario 64", 1996), g("Super Mario Bros. Wonder", 2023),
        g("Mario Kart 8 Deluxe", 2017), g("Super Smash Bros. Ultimate", 2018),
        g("Animal Crossing: New Horizons", 2020), g("Metroid Prime", 2002),
        g("The Witcher 3: Wild Hunt", 2015), g("Elden Ring", 2022),
        g("Dark Souls", 2011), g("Bloodborne", 2015),
        g("Sekiro: Shadows Die Twice", 2019), g("Red Dead Redemption 2", 2018),
        g("Grand Theft Auto V", 2013), g("The Last of Us", 2013),
        g("The Last of Us Part II", 2020), g("God of War", 2018),
        g("Uncharted 2: Among Thieves", 2009), g("Horizon Zero Dawn", 2017),
        g("Ghost of Tsushima", 2020), g("Marvel's Spider-Man", 2018),
        g("Halo: Combat Evolved", 2001), g("Halo 3", 2007),
        g("Gears of War", 2006), g("Forza Horizon 5", 2021),
        g("Minecraft", 2011), g("Portal 2", 2011),
        g("Half-Life 2", 2004), g("BioShock", 2007),
        g("Mass Effect 2", 2010), g("The Elder Scrolls V: Skyrim", 2011),
        g("Fallout: New Vegas", 2010), g("Baldur's Gate 3", 2023),
        g("Hades", 2020), g("Hollow Knight", 2017),
        g("Celeste", 2018), g("Stardew Valley", 2016),
        g("Undertale", 2015), g("Cyberpunk 2077", 2020),
        g("Final Fantasy VII", 1997), g("Final Fantasy VII Remake", 2020),
        g("Persona 5", 2016), g("Chrono Trigger", 1995),
        g("Metal Gear Solid", 1998), g("Resident Evil 4", 2005),
        g("Street Fighter II", 1991), g("Tetris Effect", 2018),
    )
}

/** 100 widely read books (title, author, first published). */
object SampleBooks {
    private fun b(title: String, author: String, year: Int) = SampleItem(title, year, author)

    val all: List<SampleItem> = listOf(
        b("Dune", "Frank Herbert", 1965), b("Nineteen Eighty-Four", "George Orwell", 1949),
        b("To Kill a Mockingbird", "Harper Lee", 1960), b("Pride and Prejudice", "Jane Austen", 1813),
        b("The Great Gatsby", "F. Scott Fitzgerald", 1925), b("The Hobbit", "J.R.R. Tolkien", 1937),
        b("The Fellowship of the Ring", "J.R.R. Tolkien", 1954), b("Brave New World", "Aldous Huxley", 1932),
        b("The Catcher in the Rye", "J.D. Salinger", 1951), b("Jane Eyre", "Charlotte Brontë", 1847),
        b("Wuthering Heights", "Emily Brontë", 1847), b("Moby-Dick", "Herman Melville", 1851),
        b("Crime and Punishment", "Fyodor Dostoevsky", 1866), b("The Brothers Karamazov", "Fyodor Dostoevsky", 1880),
        b("War and Peace", "Leo Tolstoy", 1869), b("Anna Karenina", "Leo Tolstoy", 1878),
        b("One Hundred Years of Solitude", "Gabriel García Márquez", 1967), b("Beloved", "Toni Morrison", 1987),
        b("Frankenstein", "Mary Shelley", 1818), b("Dracula", "Bram Stoker", 1897),
        b("The Lord of the Flies", "William Golding", 1954), b("Of Mice and Men", "John Steinbeck", 1937),
        b("The Grapes of Wrath", "John Steinbeck", 1939), b("Fahrenheit 451", "Ray Bradbury", 1953),
        b("Slaughterhouse-Five", "Kurt Vonnegut", 1969), b("Catch-22", "Joseph Heller", 1961),
        b("The Road", "Cormac McCarthy", 2006), b("Blood Meridian", "Cormac McCarthy", 1985),
        b("The Handmaid's Tale", "Margaret Atwood", 1985), b("Never Let Me Go", "Kazuo Ishiguro", 2005),
        b("The Remains of the Day", "Kazuo Ishiguro", 1989), b("Neuromancer", "William Gibson", 1984),
        b("Foundation", "Isaac Asimov", 1951), b("I, Robot", "Isaac Asimov", 1950),
        b("The Left Hand of Darkness", "Ursula K. Le Guin", 1969), b("A Wizard of Earthsea", "Ursula K. Le Guin", 1968),
        b("Ender's Game", "Orson Scott Card", 1985), b("Hyperion", "Dan Simmons", 1989),
        b("The Hitchhiker's Guide to the Galaxy", "Douglas Adams", 1979), b("Snow Crash", "Neal Stephenson", 1992),
        b("The Martian", "Andy Weir", 2011), b("Project Hail Mary", "Andy Weir", 2021),
        b("The Three-Body Problem", "Liu Cixin", 2008), b("Do Androids Dream of Electric Sheep?", "Philip K. Dick", 1968),
        b("Stranger in a Strange Land", "Robert A. Heinlein", 1961), b("The Name of the Wind", "Patrick Rothfuss", 2007),
        b("A Game of Thrones", "George R.R. Martin", 1996), b("The Way of Kings", "Brandon Sanderson", 2010),
        b("Mistborn: The Final Empire", "Brandon Sanderson", 2006), b("The Color of Magic", "Terry Pratchett", 1983),
        b("Good Omens", "Terry Pratchett and Neil Gaiman", 1990), b("American Gods", "Neil Gaiman", 2001),
        b("Harry Potter and the Philosopher's Stone", "J.K. Rowling", 1997), b("The Golden Compass", "Philip Pullman", 1995),
        b("The Lion, the Witch and the Wardrobe", "C.S. Lewis", 1950), b("Charlotte's Web", "E.B. White", 1952),
        b("Where the Wild Things Are", "Maurice Sendak", 1963), b("The Very Hungry Caterpillar", "Eric Carle", 1969),
        b("Matilda", "Roald Dahl", 1988), b("Charlie and the Chocolate Factory", "Roald Dahl", 1964),
        b("The Little Prince", "Antoine de Saint-Exupéry", 1943), b("Alice's Adventures in Wonderland", "Lewis Carroll", 1865),
        b("The Hunger Games", "Suzanne Collins", 2008), b("The Giver", "Lois Lowry", 1993),
        b("The Shining", "Stephen King", 1977), b("It", "Stephen King", 1986),
        b("The Stand", "Stephen King", 1978), b("Gone Girl", "Gillian Flynn", 2012),
        b("The Girl with the Dragon Tattoo", "Stieg Larsson", 2005), b("The Da Vinci Code", "Dan Brown", 2003),
        b("And Then There Were None", "Agatha Christie", 1939), b("Murder on the Orient Express", "Agatha Christie", 1934),
        b("The Hound of the Baskervilles", "Arthur Conan Doyle", 1902), b("The Big Sleep", "Raymond Chandler", 1939),
        b("Rebecca", "Daphne du Maurier", 1938), b("The Secret History", "Donna Tartt", 1992),
        b("The Goldfinch", "Donna Tartt", 2013), b("Life of Pi", "Yann Martel", 2001),
        b("The Kite Runner", "Khaled Hosseini", 2003), b("The Book Thief", "Markus Zusak", 2005),
        b("All the Light We Cannot See", "Anthony Doerr", 2014), b("Where the Crawdads Sing", "Delia Owens", 2018),
        b("The Alchemist", "Paulo Coelho", 1988), b("Things Fall Apart", "Chinua Achebe", 1958),
        b("Invisible Man", "Ralph Ellison", 1952), b("Their Eyes Were Watching God", "Zora Neale Hurston", 1937),
        b("The Sun Also Rises", "Ernest Hemingway", 1926), b("The Old Man and the Sea", "Ernest Hemingway", 1952),
        b("Mrs Dalloway", "Virginia Woolf", 1925), b("Ulysses", "James Joyce", 1922),
        b("Sapiens", "Yuval Noah Harari", 2011), b("A Brief History of Time", "Stephen Hawking", 1988),
        b("Thinking, Fast and Slow", "Daniel Kahneman", 2011), b("Guns, Germs, and Steel", "Jared Diamond", 1997),
        b("The Selfish Gene", "Richard Dawkins", 1976), b("Silent Spring", "Rachel Carson", 1962),
        b("The Diary of a Young Girl", "Anne Frank", 1947), b("Educated", "Tara Westover", 2018),
        b("The Pragmatic Programmer", "Andrew Hunt and David Thomas", 1999), b("Gödel, Escher, Bach", "Douglas Hofstadter", 1979),
    )
}

/** Things around the house, by room. */
object SampleHousehold {
    private fun h(room: String, vararg titles: String) = titles.map { SampleItem(it, subTag = room) }

    val all: List<SampleItem> =
        h(
            "Kitchen",
            "Cast iron skillet 12\"", "Stand mixer", "Chef's knife 8\"", "Cutting board, bamboo", "Electric kettle",
            "Blender", "Slow cooker 6 qt", "Toaster, 2-slice", "Measuring cups set", "Mixing bowls, stainless",
            "Rice cooker", "Dutch oven 5.5 qt", "Coffee grinder", "French press", "Waffle iron",
        ) + h(
            "Tools",
            "Cordless drill", "Hammer, 16 oz", "Screwdriver set", "Tape measure 25 ft", "Level, 24\"",
            "Stud finder", "Socket wrench set", "Adjustable wrench", "Utility knife", "Pliers set",
            "Hex key set", "Extension cord 50 ft", "Shop vacuum", "Ladder, 6 ft step", "Caulk gun",
        ) + h(
            "Bathroom",
            "Hair dryer", "Electric toothbrush", "Bath towels (set of 4)", "Bath mat", "Shower caddy",
            "Plunger", "Scale, digital", "First aid kit", "Hair clippers", "Toilet brush",
        ) + h(
            "Living room",
            "Throw blanket", "Floor lamp", "Table lamp", "Bluetooth speaker", "Board game: Catan",
            "Board game: Ticket to Ride", "Jigsaw puzzle 1000 pc", "Picture frame 8x10", "Candle holders (pair)", "Vase, ceramic",
        ) + h(
            "Garage",
            "Bike pump", "Jumper cables", "Snow shovel", "Garden hose 50 ft", "Pruning shears",
            "Leaf rake", "Cooler, 48 qt", "Camping tent, 4 person", "Sleeping bag", "Folding chairs (pair)",
        )
}

/** Spare and installed computer parts, by kind. */
object SampleComputerParts {
    private fun c(kind: String, vararg titles: String) = titles.map { SampleItem(it, subTag = kind) }

    val all: List<SampleItem> =
        c(
            "CPU",
            "AMD Ryzen 7 7800X3D", "AMD Ryzen 5 5600X", "Intel Core i7-13700K", "Intel Core i5-12400F", "AMD Ryzen 9 7950X",
        ) + c(
            "Graphics card",
            "NVIDIA GeForce RTX 4070", "NVIDIA GeForce RTX 3060 12GB", "AMD Radeon RX 7800 XT", "NVIDIA GeForce GTX 1080",
            "AMD Radeon RX 6600",
        ) + c(
            "Memory",
            "Corsair Vengeance 32GB DDR5-6000 (2x16GB)", "G.Skill Ripjaws V 16GB DDR4-3200 (2x8GB)",
            "Kingston Fury Beast 32GB DDR4-3600", "Crucial 16GB DDR4 SODIMM", "Corsair LPX 8GB DDR4-2400",
        ) + c(
            "Storage",
            "Samsung 990 Pro 2TB NVMe SSD", "WD Black SN850X 1TB NVMe SSD", "Crucial MX500 1TB SATA SSD",
            "Seagate BarraCuda 4TB HDD", "WD Red Plus 8TB HDD", "SanDisk Extreme 1TB portable SSD",
        ) + c(
            "Motherboard",
            "ASUS ROG Strix B650E-F", "MSI MAG B550 Tomahawk", "Gigabyte Z790 Aorus Elite", "ASRock B450M Pro4",
        ) + c(
            "Power supply",
            "Corsair RM850x 850W", "Seasonic Focus GX-750", "EVGA SuperNOVA 650 G5",
        ) + c(
            "Cooling",
            "Noctua NH-D15", "Arctic Liquid Freezer II 280", "be quiet! Pure Rock 2", "Noctua NF-A12x25 fan",
            "Thermal paste, Arctic MX-4",
        ) + c(
            "Cables & adapters",
            "USB-C to USB-C cable 2m", "DisplayPort 1.4 cable 2m", "HDMI 2.1 cable 3m", "SATA data cables (pack of 4)",
            "Cat 6 Ethernet cable 10 ft", "USB-C hub, 7-in-1", "PCIe Wi-Fi 6E card",
        ) + c(
            "Peripherals",
            "Logitech MX Master 3S mouse", "Keychron K2 keyboard", "Dell U2723QE 27\" monitor", "Logitech C920 webcam",
            "Blue Yeti microphone",
        )
}
