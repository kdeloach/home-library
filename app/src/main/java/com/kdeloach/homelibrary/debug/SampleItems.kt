package com.kdeloach.homelibrary.debug

import com.kdeloach.homelibrary.data.Category

/** One sample item: a title, plus the author and year for books or the sub-tag for other items. */
data class SampleItem(val title: String, val year: Int? = null, val author: String? = null, val subTag: String? = null)

/**
 * The developer options' test fixtures. Each set's barcodes start with
 * [SAMPLE_BARCODE_PREFIX] and its own [code], so "Remove samples" clears them all.
 * Movie and book artwork isn't included; it's looked up as covers come into view.
 * Other items are tagged [tag] › their [SampleItem.subTag], to exercise nested tags.
 */
enum class SampleSet(val label: String, val category: Category, val code: String, val tag: String?) {
    Movies("movies", Category.Movie, "", null),
    Books("books", Category.Book, "B", null),
    Household("household objects", Category.Misc, "H", "Household"),
    ComputerParts("computer parts", Category.Misc, "C", "Computer parts"),
    ;

    val items: List<SampleItem>
        get() = when (this) {
            Movies -> SampleMovies.all.map { (title, year) -> SampleItem(title, year) }
            Books -> SampleBooks.all
            Household -> SampleHousehold.all
            ComputerParts -> SampleComputerParts.all
        }

    fun barcode(index: Int): String = sampleBarcode(index, code)
}

fun sampleBarcode(index: Int, code: String): String =
    SAMPLE_BARCODE_PREFIX + code + (index + 1).toString().padStart(3, '0')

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
