package com.example.data.local

import com.example.domain.engine.TextCleaner
import com.example.domain.model.PassageDocument
import com.example.domain.model.PassageSource
import com.example.domain.model.PassageTheme

object CuratedPassages {

    val all: List<PassageDocument> by lazy {
        listOf(
            buildDoc(
                id = "curated_story_conservatory",
                title = "The Crimson Conservatory",
                subtitle = "Short Mystery Story",
                source = PassageSource.CURATED,
                theme = PassageTheme.LITERATURE,
                body = """
                    Rain tapped steadily against the iron lattice of the conservatory roof as Clara adjusted the brass lantern on her cluttered desk. For forty years, the botanical archive had remained sealed behind heavy mahogany doors, its tall glass panes clouded with winter frost and neglected ivy. Every catalogued specimen inside carried a handwritten parchment tag tied with faded scarlet ribbon.

                    She opened the heavy leather ledger and traced the faded sepia ink with her forefinger. Three entries from the autumn expedition were missing their corresponding glass vials, yet the previous curator's meticulous index insisted nothing had ever left the chamber. Across the stone corridor, a warped floorboard groaned beneath an unexpected footstep, sending a gentle ripple across the porcelain basin near the threshold.

                    Clara lowered the oil wick until only an amber ember remained, then stepped silently behind the towering fern alcove. Through the damp tropical leaves, she watched a tall silhouette pause beside the central pedestal, lift a silver compass from a wool coat pocket, and align its trembling needle with the northern meridian etched into the marble floor.

                    A faint draft carried the scent of cedar smoke and wet wool toward the gallery balcony. From her sheltered corner, Clara noticed a tiny brass key hanging from the visitor's glove, identical in shape to the spare lock she had discovered tucked inside the dried orchid drawer that afternoon. When the figure knelt to inspect the sandstone plinth, tiny flakes of red wax fell onto the mosaic tiles.

                    Before she could decide whether to announce herself or stay hidden, the visitor slipped a folded telegram beneath the pedestal base and vanished toward the courtyard gate. Clara stepped back into the lantern glow, lifted the crisp envelope with cautious fingers, and read the single postmark stamped across its corner.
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
                    "meridian" to "Imaginary north-south line etched in marble",
                    "telegram" to "Folded urgent message slipped under stone",
                    "postmark" to "Official postal stamp across the envelope corner"
                )
            ),
            buildDoc(
                id = "curated_astronomy_nebula",
                title = "Pillars of Cosmic Dust",
                subtitle = "Deep Space & Astrophysics",
                source = PassageSource.WIKIPEDIA,
                theme = PassageTheme.ASTRONOMY,
                body = """
                    Far beyond the outer spiral arms of our galaxy, immense clouds of ionized hydrogen and silicate dust slowly collapse under their own gravity to ignite infant stars. When fierce ultraviolet radiation from nearby massive suns sweeps across these cold nurseries, it carves towering pillars and luminous shockfronts along the dense molecular boundary.

                    Infrared telescopes peer directly through opaque cosmic curtains that once concealed embryonic stellar clusters from ground-based optical observatories. Within those sheltered pockets, swirling accretion disks gradually flatten around newborn protostars, gathering rocky grains that may eventually coalesce into terrestrial planets, asteroid belts, and icy moons orbiting in wide resonance.

                    By measuring subtle Doppler shifts in emission spectra across millennia of starlight, astronomers reconstruct the turbulent birth and eventual dispersal of every celestial cradle drifting through interstellar space. Shock waves from older exploding supernovae compress neighboring filaments, triggering fresh waves of star formation long after the parent cluster has drifted apart.

                    Modern space arrays capture narrow spectral fingerprints from complex carbon molecules floating inside these darkened clouds. Water vapor frost clinging to microscopic mineral dust grains provides the raw chemical reservoir from which future oceans and early atmospheres condense around warming young suns.

                    Over tens of millions of years, fierce stellar winds erode the surrounding gas columns completely, leaving behind an open cluster of bright blue stars marching steadily around the galactic core. What began as a shadowy curtain of cold dust finishes its cycle as a radiant lantern illuminating distant spiral lanes.
                """.trimIndent(),
                clues = mapOf(
                    "galaxy" to "Vast gravitationally bound system of billions of stars",
                    "gravity" to "Fundamental attractive force pulling cosmic matter inward",
                    "ultraviolet" to "High-energy radiation beyond violet visible light",
                    "opaque" to "Not transparent; blocking ordinary light",
                    "embryonic" to "In an early forming stage before full development",
                    "accretion" to "Gradual accumulation of dust and gas around a center",
                    "terrestrial" to "Rocky and Earth-like in planetary composition",
                    "turbulent" to "Marked by swirling, chaotic motion",
                    "celestial" to "Positioned in or relating to the sky and outer space",
                    "filaments" to "Thread-like strands of cosmic gas compressed by shocks",
                    "reservoir" to "Natural chemical supply held on icy mineral grains"
                )
            ),
            buildDoc(
                id = "curated_biology_bioluminescence",
                title = "Bioluminescent Signaling in Deep Pelagic Zones",
                subtitle = "Marine Neurobiology",
                source = PassageSource.RESEARCH,
                theme = PassageTheme.BIOLOGY,
                body = """
                    In mesopelagic ocean trenches where sunlight fails to penetrate beyond two hundred meters, organisms rely extensively on biochemical luminescence for predation deterrence, spatial orientation, and reproductive signaling. Using autonomous underwater spectrometers, researchers recorded eighty-four distinct emission waveforms across gelatinous siphonophores and deep-water lanternfish populations.

                    Spectral analysis demonstrates that narrow-band cyan emissions maintain higher transmission fidelity through particulate turbidity than broader emerald wavelengths. Furthermore, synchronized pulse intervals observed during nocturnal vertical migrations suggest an emergent coordination mechanism that reduces energetic expenditure per individual organism while confusing patrolling predators above.

                    Field expeditions deployed tethered optical arrays beneath drifting thermal currents to log real-time responses between neighboring shoals. Whenever a distant flash swept past a canyon wall, nearby crustaceans adjusted both the cadence and brightness of their abdominal photophores within fractions of a second, revealing unexpected neural precision in cold abyssal habitats.

                    Laboratory enzyme assays confirmed that subtle structural shifts around the luciferin binding pocket tune emission color without altering cellular oxygen demand. Across multiple lineages, twilight swimmers evolved transparent tissue shields that direct light strictly downward, erasing their own dark silhouettes against the faint overhead starlight filtering from the surface.

                    These quantitative findings challenge traditional assumptions of solitary random flashing and establish an empirical framework for designing low-power optical telemetry systems inspired by abyssal marine physiology. Future submersibles may mimic these gentle pulse codes to monitor fragile deep-sea ecosystems without disturbing resident wildlife.
                """.trimIndent(),
                clues = mapOf(
                    "penetrate" to "Pass through or pierce into deeper water",
                    "luminescence" to "Emission of cold chemical light by living creatures",
                    "deterrence" to "Discouraging predators from attacking",
                    "autonomous" to "Self-operating without a human pilot",
                    "waveforms" to "Shapes of light signals recorded over time",
                    "turbidity" to "Cloudiness in water caused by suspended particles",
                    "synchronized" to "Occurring at the exact same rhythm or time",
                    "photophores" to "Light-producing organs on deep-sea animals",
                    "empirical" to "Verified by direct observation and data",
                    "telemetry" to "Remote measurement and transmission of data",
                    "submersibles" to "Small research craft built for deep ocean dives"
                )
            ),
            buildDoc(
                id = "curated_history_antikythera",
                title = "The Antikythera Mechanism",
                subtitle = "Ancient Astronomy & Engineering",
                source = PassageSource.WIKIPEDIA,
                theme = PassageTheme.HISTORY,
                body = """
                    Discovered in 1901 inside a Roman-era shipwreck off a rocky Greek island, the Antikythera mechanism is an intricate hand-powered bronze astronomical calculator dating to the second century before the common era. Although corroded into eighty-two encrusted fragments by two millennia beneath Mediterranean currents, radiographic imaging uncovered more than thirty interlocking precision gears.

                    By rotating a lateral crank, ancient astronomers could predict solar eclipses, track the irregular elliptical orbit of the moon, and determine the exact four-year cycle of athletic festivals across Hellenic city-states. A differential gear assembly reconstructed from the surviving plates indicates mechanical ingenuity centuries ahead of medieval European clockmaking.

                    High-resolution surface tomography later revealed thousands of microscopic Greek inscriptions engraved across the front and rear bronze panels. Those technical manuals describe planetary stations, seasonal star risings, and a nineteen-year lunar calendar designed to keep agricultural months aligned with solar harvests across changing decades.

                    Tiny bronze pointers tipped with colored stone beads originally swept around spiral dials cut into thin brass sheets. Researchers building working replicas found that the triangular gear teeth turned smoothly only when filed to remarkably uniform tolerances, implying specialized workshop tools, lathes, and mathematical treatises now lost to history.

                    Modern scholars continue to debate whether the busy artisans of Rhodes produced multiple portable instruments of comparable complexity, or whether this celebrated relic survived as a singular masterwork commissioned for maritime navigation or philosophical instruction inside a Mediterranean academy.
                """.trimIndent(),
                clues = mapOf(
                    "shipwreck" to "Sunken vessel where the device was found",
                    "corroded" to "Gradually damaged by saltwater over centuries",
                    "fragments" to "Broken pieces recovered from the seabed",
                    "radiographic" to "X-ray imaging used to peer inside bronze",
                    "interlocking" to "Gears whose teeth fit and turn together",
                    "elliptical" to "Shaped like a stretched oval orbit",
                    "differential" to "Clever gear arrangement comparing two rotations",
                    "ingenuity" to "Cleverness and inventiveness in engineering",
                    "tomography" to "Layered cross-section scanning of hidden text",
                    "replicas" to "Accurate working copies built by researchers",
                    "maritime" to "Connected with sea voyages and navigation"
                )
            ),
            buildDoc(
                id = "curated_tech_typefaces",
                title = "Restoring Forgotten Metal Typefaces",
                subtitle = "Typography & Digital Craft",
                source = PassageSource.NEWS,
                theme = PassageTheme.TECHNOLOGY,
                body = """
                    Inside a sunlit workshop near Horniman Circle, master punchcutters and young digital designers are collaborating to rescue rare Devanagari and Latin display fonts cast in lead nearly ninety years ago. Dozens of dusty wooden drawers yielded brass matrices whose crisp serifs once graced morning newspapers, theater playbills, and influential literary journals across western port cities.

                    Rather than smoothing away every quirk of ink spread on cotton rag paper, the restoration team photographs each letterpress impression under raking light to preserve subtle wedge terminals and balanced counter spaces. The resulting open-source font families have already appeared in independent bookstores, public museum signage, and regional university publications.

                    Archive volunteers spend quiet afternoons sorting brittle specimen sheets, matching mismatched numeral sets, and documenting foundry stamps etched along metal shanks. Many historic glyphs lacked companion punctuation or matching bold weights, prompting contemporary engineers to draw missing glyphs while respecting original stroke contrast.

                    High-resolution Bezier outlines now translate hand-carved steel punches into variable digital files that scale effortlessly between wristwatches and street posters. Yet the team still tests every new family on a cast-iron cylinder press to verify how rhythm, spacing, and visual warmth hold together on physical paper.

                    Founders of the collective say their growing archive proves that mechanical craft and modern screen legibility share a common foundation: generous aperture, clear proportion, and deep respect for the unhurried reader.
                """.trimIndent(),
                clues = mapOf(
                    "collaborating" to "Working jointly between artisans and designers",
                    "matrices" to "Brass molds used to cast metal letters",
                    "playbills" to "Printed theater posters and programs",
                    "impression" to "Mark pressed onto paper by inked metal type",
                    "terminals" to "Shaped ends of letter strokes",
                    "specimen" to "Printed sample sheet showing every letterform",
                    "collective" to "Group of creators sharing an archive project",
                    "contemporary" to "Belonging to the present modern era",
                    "legibility" to "Ease with which individual letters are read",
                    "proportion" to "Harmonious size relationship between parts"
                )
            ),
            buildDoc(
                id = "curated_novel_baskervilles",
                title = "Baker Street Morning",
                subtitle = "Arthur Conan Doyle • Public Domain",
                source = PassageSource.LITERATURE,
                theme = PassageTheme.LITERATURE,
                body = """
                    Mr. Sherlock Holmes, who was usually very late in the mornings, save upon those not infrequent occasions when he was up all night, was seated calmly at the breakfast table. I stood upon the hearth-rug and picked up the stick which our unknown visitor had left behind him the night before. It was a fine, thick piece of dark wood, bulbous-headed, of the sort which is known in London as a Penang lawyer.

                    Just under the rounded head was a broad silver band nearly an inch across. On this metal collar was engraved an inscription bearing the initials of a country physician and a date from five years earlier. It was just such a walking stick as the old-fashioned family practitioner used to carry, dignified, solid, and quietly reassuring to anxious patients.

                    Holmes was sitting with his back to me, and I had given him no sign of my occupation. Yet as I turned the heavy cane toward the window to examine the battered iron ferrule, he remarked quietly from behind his coffee cup that our missing caller must have walked several miles across rough gravel before reaching our doorstep.

                    I stared at the scarred tip in mild astonishment, wondering what silent reflection in the silver teapot had betrayed my movements across the carpet. Holmes turned his chair smoothly, smiled at my puzzled expression, and gestured toward the worn brass collar scratched along the lower rim by heavy use in wet weather.

                    In another moment he had retrieved a small magnifying lens from the mantelpiece, ready to reconstruct the character, habits, and probable errand of the mysterious doctor who might return before noon to reclaim his forgotten property.
                """.trimIndent(),
                clues = mapOf(
                    "breakfast" to "First meal of the day where Holmes sat",
                    "bulbous" to "Swollen or rounded at the top of the stick",
                    "engraved" to "Carved permanently into the silver band",
                    "inscription" to "Words or initials etched onto metal",
                    "physician" to "Country medical doctor mentioned on the band",
                    "dignified" to "Having a composed, serious, noble manner",
                    "occupation" to "Activity or task Watson was engaged in",
                    "ferrule" to "Metal tip at the bottom end of a walking cane",
                    "gravel" to "Loose small stones worn against the cane tip",
                    "astonishment" to "Sudden surprise felt when Holmes spoke"
                )
            ),
            buildDoc(
                id = "curated_world_thames",
                title = "Midnight Transit Beneath the Thames",
                subtitle = "Urban Engineering & Heritage",
                source = PassageSource.NEWS,
                theme = PassageTheme.WORLD,
                body = """
                    Engineers inspecting the Victorian brick arches beneath London's eastern docks reported this week that the century-old masonry has weathered rising tidal pressure remarkably well. Working between midnight and four in the morning to avoid commuter disruption, specialist surveyors deployed tripod laser scanners along three kilometers of curved subterranean tunnel.

                    The digital survey revealed hairline mortar fractures near an abandoned ventilation shaft, prompting transit authorities to schedule targeted lime-grout injections over the coming autumn. Historians accompanying the nocturnal crew noted that hand-stamped maker marks from nineteenth-century kilns remain crisp along the upper vault despite decades of damp river air.

                    Portable acoustic sensors mounted inside cast-iron drainage niches track tiny vibrations whenever freight barges pass overhead through the muddy estuary. By comparing current readings with nineteenth-century survey notebooks, structural teams distinguish harmless seasonal settling from genuine water seepage requiring immediate masonry reinforcement.

                    Work crews haul equipment down spiral service stairways wrapped in moisture meters and copper wiring, turning brief maintenance windows into choreographed precision operations before dawn trains resume service across the capital.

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
                    "estuary" to "Tidal river mouth where barges pass above",
                    "pedestrian" to "Walkway intended for people on foot",
                    "excavation" to "Digging work that left behind old lamps"
                )
            ),
            buildDoc(
                id = "curated_world_saltflats",
                title = "Cartographer of the Salt Flats",
                subtitle = "Travel & Memory",
                source = PassageSource.CURATED,
                theme = PassageTheme.WORLD,
                body = """
                    After the seasonal floodwaters evaporated, the high plateau transformed into a blinding mirror of hexagonal salt crusts stretching toward purple volcanoes on the distant horizon. Mateo unfolded his linen tripod and anchored the brass theodolite against the dry highland wind that swept down from the mountain pass every afternoon.

                    For three decades he had charted disappearing caravan trails, sunken cisterns, and wind-carved stone cairns before fierce sandstorms could erase their faint coordinates. Unlike orbital satellite surveys that flattened the living landscape into sterile grids, his watercolor notebook margins carefully recorded where wild flamingos nested and which limestone ridges echoed with distant afternoon thunder.

                    At midday, mirages lifted jagged basalt islands several inches above the pale horizon, turning familiar landmarks into floating ships of stone. Mateo waited patiently beside his canvas pack until cool shadows lengthened and the deceptive shimmering air settled cleanly along the salt crust.

                    Local herders occasionally rode across the basin carrying woven saddlebags of dried herbs and wool blankets, trading stories about forgotten springs beneath the western dunes. Every conversation added another handwritten footnote beside his neat pencil elevations and compass bearings.

                    By dusk, the vast horizon softened from cool alabaster to deep glowing carmine. Mateo packed his ink brushes into a weathered cedar case, knowing tomorrow's dawn would reveal fresh crystalline ridges waiting patiently to be measured across the quiet plain.
                """.trimIndent(),
                clues = mapOf(
                    "evaporated" to "Turned from floodwater into vapor under the sun",
                    "hexagonal" to "Six-sided geometric pattern in the salt crust",
                    "theodolite" to "Precision surveying instrument on a tripod",
                    "cisterns" to "Underground reservoirs for storing water",
                    "coordinates" to "Latitude and longitude map numbers",
                    "limestone" to "Pale sedimentary rock ridges",
                    "mirages" to "Optical illusions shimmering over hot salt",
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
        theme: PassageTheme,
        body: String,
        clues: Map<String, String>
    ): PassageDocument {
        val cleaned = TextCleaner.cleanCustomText(body, maxWords = 680)
        return PassageDocument(
            id = id,
            title = title,
            subtitle = subtitle,
            source = source,
            theme = theme,
            cleanedBody = cleaned,
            wordCount = TextCleaner.countWords(cleaned),
            handcraftedClues = clues
        )
    }
}
