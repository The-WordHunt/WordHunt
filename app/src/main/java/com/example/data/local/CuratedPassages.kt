package com.example.data.local

import com.example.domain.engine.TextCleaner
import com.example.domain.model.PassageDocument
import com.example.domain.model.PassageSource

object CuratedPassages {

    val all: List<PassageDocument> by lazy {
        listOf(
            buildDoc(
                id = "curated_story_conservatory",
                title = "The Crimson Conservatory",
                subtitle = "Short Mystery Story • 3 min read",
                source = PassageSource.CURATED,
                body = """
                    Rain tapped against the iron lattice of the conservatory roof as Clara adjusted the brass lantern on her desk. For forty years, the botanical archive had remained sealed behind heavy mahogany doors, its glass panes clouded with winter frost and neglected ivy. Every catalogued specimen inside carried a handwritten parchment tag tied with faded scarlet ribbon.

                    She opened the leather ledger and traced the faded ink with her forefinger. Three entries from the autumn expedition were missing their corresponding glass vials, yet the curator's meticulous index insisted nothing had ever left the chamber. Across the stone corridor, a floorboard groaned beneath an unexpected footstep, sending a ripple across the porcelain basin near the threshold.

                    Clara lowered the wick until only an amber ember remained, then stepped behind the towering fern alcove. Through the damp leaves, she watched a silhouette pause beside the central pedestal, lift a silver compass from a wool coat pocket, and align its trembling needle with the northern meridian etched into the marble floor.
                """.trimIndent(),
                clues = mapOf(
                    "conservatory" to "Glass-roofed building for delicate plants",
                    "lantern" to "Portable enclosed light Clara adjusted",
                    "mahogany" to "Dark reddish-brown wood of the sealed doors",
                    "parchment" to "Stiff paper material used for specimen tags",
                    "meticulous" to "Showing extreme care about tiny details",
                    "corridor" to "Long stone hallway where a floorboard groaned",
                    "porcelain" to "Delicate white ceramic of the water basin",
                    "silhouette" to "Dark outline of a person seen through leaves",
                    "pedestal" to "Central stone stand in the room",
                    "meridian" to "Imaginary north-south line etched in marble"
                )
            ),
            buildDoc(
                id = "curated_novel_baskervilles",
                title = "Baker Street Morning",
                subtitle = "Classic Literature • Arthur Conan Doyle (Public Domain)",
                source = PassageSource.LITERATURE,
                body = """
                    Mr. Sherlock Holmes, who was usually very late in the mornings, save upon those not infrequent occasions when he was up all night, was seated at the breakfast table. I stood upon the hearth-rug and picked up the stick which our visitor had left behind him the night before. It was a fine, thick piece of wood, bulbous-headed, of the sort which is known as a Penang lawyer.

                    Just under the head was a broad silver band nearly an inch across. On this was engraved an inscription bearing the initials of a country physician and a date from five years earlier. It was just such a stick as the old-fashioned family practitioner used to carry, dignified, solid, and reassuring.

                    Holmes was sitting with his back to me, and I had given him no sign of my occupation. Yet as I turned the cane toward the window to examine the battered ferrule, he remarked quietly from behind his coffee cup that the visitor must have walked several miles across rough gravel before reaching our doorstep.
                """.trimIndent(),
                clues = mapOf(
                    "breakfast" to "First meal of the day where Holmes sat",
                    "bulbous" to "Swollen or rounded at the top of the stick",
                    "engraved" to "Carved permanently into the silver band",
                    "inscription" to "Words or initials etched onto metal",
                    "physician" to "Country medical doctor mentioned on the band",
                    "practitioner" to "Someone actively engaged in medicine",
                    "dignified" to "Having a composed, serious, noble manner",
                    "occupation" to "Activity or task Watson was engaged in",
                    "ferrule" to "Metal tip at the bottom end of a walking cane",
                    "gravel" to "Loose small stones worn against the cane tip"
                )
            ),
            buildDoc(
                id = "curated_newspaper_thames",
                title = "Midnight Transit Beneath the Thames",
                subtitle = "Broadsheet Dispatch • Engineering & Heritage",
                source = PassageSource.NEWS,
                body = """
                    Engineers inspecting the Victorian brick arches beneath London's eastern docks reported this week that the century-old masonry has weathered rising tidal pressure remarkably well. Working between midnight and four in the morning to avoid commuter disruption, specialist surveyors deployed laser scanners along three kilometers of curved subterranean tunnel.

                    The digital survey revealed hairline mortar fractures near an abandoned ventilation shaft, prompting transit authorities to schedule targeted lime-grout injections over the coming autumn. Historians accompanying the nocturnal crew noted that hand-stamped maker marks from nineteenth-century kilns remain crisp along the upper vault.

                    Once the structural reinforcement concludes, city planners intend to open an adjoining pedestrian gallery displaying archival blueprints, brass pressure gauges, and original excavation lamps recovered during the modern refurbishment.
                """.trimIndent(),
                clues = mapOf(
                    "masonry" to "Stonework or brickwork of the Victorian arches",
                    "commuter" to "Daily traveler avoided by midnight crews",
                    "surveyors" to "Specialists measuring the tunnel geometry",
                    "subterranean" to "Existing or operating beneath the earth's surface",
                    "fractures" to "Tiny cracks discovered in the mortar",
                    "ventilation" to "Air-circulation shaft now abandoned",
                    "nocturnal" to "Active during the night hours",
                    "reinforcement" to "Process of strengthening the structure",
                    "pedestrian" to "Walkway intended for people on foot",
                    "excavation" to "Digging work that left behind old lamps"
                )
            ),
            buildDoc(
                id = "curated_research_bioluminescence",
                title = "Bioluminescent Signaling in Deep Pelagic Zones",
                subtitle = "Research Abstract • Marine Neurobiology",
                source = PassageSource.RESEARCH,
                body = """
                    In mesopelagic ocean trenches where sunlight fails to penetrate beyond two hundred meters, organisms rely extensively on biochemical luminescence for predation deterrence, spatial orientation, and reproductive signaling. Using autonomous underwater spectrometers, we recorded eighty-four distinct emission waveforms across gelatinous siphonophores and lanternfish populations.

                    Our spectral analysis demonstrates that narrow-band cyan emissions maintain higher transmission fidelity through particulate turbidity than broader emerald wavelengths. Furthermore, synchronized pulse intervals observed during nocturnal vertical migrations suggest an emergent coordination mechanism that reduces energetic expenditure per individual organism.

                    These quantitative findings challenge traditional assumptions of solitary random flashing and establish an empirical framework for designing low-power optical telemetry systems inspired by abyssal marine physiology.
                """.trimIndent(),
                clues = mapOf(
                    "penetrate" to "Pass through or pierce into deeper water",
                    "luminescence" to "Emission of light without high heat",
                    "deterrence" to "Discouraging predators from attacking",
                    "autonomous" to "Self-operating without a human pilot",
                    "waveforms" to "Shapes of light signals recorded over time",
                    "spectral" to "Relating to the spectrum of wavelengths",
                    "turbidity" to "Cloudiness in water caused by particles",
                    "synchronized" to "Occurring at the exact same rhythm or time",
                    "empirical" to "Verified by direct observation and data",
                    "telemetry" to "Remote measurement and transmission of data"
                )
            ),
            buildDoc(
                id = "curated_wiki_antikythera",
                title = "The Antikythera Mechanism",
                subtitle = "Encyclopedia • Ancient Astronomy",
                source = PassageSource.WIKIPEDIA,
                body = """
                    Discovered in 1901 inside a Roman-era shipwreck off a Greek island, the Antikythera mechanism is an intricate hand-powered bronze astronomical calculator dating to the second century before the common era. Although corroded into eighty-two fragments by two millennia beneath Mediterranean currents, radiographic imaging uncovered more than thirty interlocking precision gears.

                    By rotating a lateral crank, ancient astronomers could predict solar eclipses, track the irregular elliptical orbit of the moon, and determine the exact four-year cycle of athletic festivals across Hellenic city-states. A differential gear assembly reconstructed from the surviving plates indicates mechanical ingenuity centuries ahead of medieval clockmaking.

                    Modern scholars continue to debate whether the workshop of Rhodes produced multiple portable instruments of comparable complexity, or whether this celebrated relic survived as a singular masterwork commissioned for maritime navigation and celestial instruction.
                """.trimIndent(),
                clues = mapOf(
                    "shipwreck" to "Sunken vessel where the device was found",
                    "astronomical" to "Relating to stars, planets, and eclipses",
                    "corroded" to "Gradually damaged by saltwater over centuries",
                    "fragments" to "Broken pieces recovered from the seabed",
                    "radiographic" to "X-ray imaging used to peer inside bronze",
                    "interlocking" to "Gears whose teeth fit and turn together",
                    "elliptical" to "Shaped like a stretched oval orbit",
                    "differential" to "Clever gear arrangement comparing two rotations",
                    "ingenuity" to "Cleverness and inventiveness in engineering",
                    "celestial" to "Positioned in or relating to the sky"
                )
            ),
            buildDoc(
                id = "curated_newspaper_typefaces",
                title = "Restoring Forgotten Metal Typefaces",
                subtitle = "Culture Chronicle • Typography & Print",
                source = PassageSource.NEWS,
                body = """
                    Inside a sunlit workshop near Horniman Circle, master punchcutters and young digital designers are collaborating to rescue rare Devanagari and Latin display fonts cast in lead nearly ninety years ago. Dozens of dusty wooden drawers yielded brass matrices whose crisp serifs once graced morning newspapers, theater playbills, and literary journals.

                    Rather than smoothing away every quirk of ink spread on cotton rag paper, the restoration team photographs each letterpress impression under raking light to preserve subtle wedge terminals and balanced counter spaces. The resulting open-source font families have already appeared in independent bookstores and university publications.

                    Founders of the collective say their archive proves that mechanical craft and contemporary screen legibility share a common foundation: generous aperture, clear proportion, and respect for the unhurried reader.
                """.trimIndent(),
                clues = mapOf(
                    "collaborating" to "Working jointly between artisans and designers",
                    "matrices" to "Brass molds used to cast metal letters",
                    "playbills" to "Printed theater posters and programs",
                    "impression" to "Mark pressed onto paper by inked metal type",
                    "terminals" to "Shaped ends of letter strokes",
                    "publications" to "Printed or digital journals and books",
                    "collective" to "Group of creators sharing an archive project",
                    "contemporary" to "Belonging to the present modern era",
                    "legibility" to "Ease with which individual letters are read",
                    "proportion" to "Harmonious size relationship between parts"
                )
            ),
            buildDoc(
                id = "curated_literature_wonderland",
                title = "Down the Rabbit-Hole",
                subtitle = "Classic Novel • Lewis Carroll (Public Domain)",
                source = PassageSource.LITERATURE,
                body = """
                    Alice was beginning to get very tired of sitting by her sister on the bank, and of having nothing to do: once or twice she had peeped into the book her sister was reading, but it had no pictures or conversations in it, and what is the use of a book without pictures or conversation?

                    So she was considering in her own mind, as well as she could, for the hot day made her feel very sleepy and stupid, whether the pleasure of making a daisy-chain would be worth the trouble of getting up and picking the daisies, when suddenly a White Rabbit with pink eyes ran close by her.

                    There was nothing so very remarkable in that; nor did Alice think it so very much out of the way to hear the Rabbit say to itself that it would be late; yet when the creature actually took a watch out of its waistcoat-pocket, and looked at it, and then hurried on, Alice started to her feet and ran across the field after it.
                """.trimIndent(),
                clues = mapOf(
                    "beginning" to "Starting to feel tired on the riverbank",
                    "conversations" to "Spoken dialogues missing from her sister's book",
                    "considering" to "Thinking carefully in her own mind",
                    "pleasure" to "Enjoyment of weaving a daisy-chain",
                    "suddenly" to "Happening quickly without warning",
                    "remarkable" to "Unusual or worthy of special attention",
                    "creature" to "Living animal that checked the time",
                    "waistcoat" to "Sleeveless garment with a watch pocket",
                    "hurried" to "Moved quickly forward across the field"
                )
            ),
            buildDoc(
                id = "curated_story_saltflats",
                title = "Cartographer of the Salt Flats",
                subtitle = "Original Fiction • Travel & Memory",
                source = PassageSource.CURATED,
                body = """
                    After the seasonal floodwaters evaporated, the high plateau transformed into a blinding mirror of hexagonal salt crusts stretching toward purple volcanoes on the horizon. Mateo unfolded his linen tripod and anchored the brass theodolite against the dry highland wind that swept down from the pass every afternoon.

                    For three decades he had charted disappearing caravan trails, sunken cisterns, and wind-carved cairns before sandstorms could erase their coordinates. Unlike satellite surveys that flattened the landscape into sterile grids, his watercolor margins recorded where wild flamingos nested and which limestone ridges echoed with distant thunder.

                    By dusk, the horizon softened from alabaster to deep carmine. Mateo packed his ink brushes into a cedar case, knowing tomorrow's dawn would reveal fresh crystalline ridges waiting patiently to be measured.
                """.trimIndent(),
                clues = mapOf(
                    "evaporated" to "Turned from floodwater into vapor under the sun",
                    "hexagonal" to "Six-sided geometric pattern in the salt crust",
                    "theodolite" to "Precision surveying instrument on a tripod",
                    "highland" to "Elevated mountain plateau region",
                    "cisterns" to "Underground reservoirs for storing water",
                    "coordinates" to "Latitude and longitude map numbers",
                    "limestone" to "Pale sedimentary rock ridges",
                    "alabaster" to "Smooth translucent white stone color",
                    "carmine" to "Vivid crimson-red shade at dusk",
                    "crystalline" to "Clear, sharply faceted mineral ridges"
                )
            )
        )
    }

    private fun buildDoc(
        id: String,
        title: String,
        subtitle: String,
        source: PassageSource,
        body: String,
        clues: Map<String, String>
    ): PassageDocument {
        val cleaned = TextCleaner.cleanCustomText(body, maxWords = 600)
        return PassageDocument(
            id = id,
            title = title,
            subtitle = subtitle,
            source = source,
            cleanedBody = cleaned,
            wordCount = TextCleaner.countWords(cleaned),
            handcraftedClues = clues
        )
    }
}
