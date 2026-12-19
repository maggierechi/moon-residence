package com.moonresidence.content

import com.moonresidence.world.MoonWorld.Exhibit

data class ExhibitInfo(val id: String, val title: String, val subtitle: String, val body: String)

/** What visitors learn at Tranquility Base, the Apollo 11 landing site. */
object Exhibits {
    val all: List<ExhibitInfo> = listOf(
        ExhibitInfo(
            Exhibit.EAGLE,
            "Eagle's descent stage",
            "Landed 20 July 1969, 20:17 UTC",
            "Neil Armstrong and Buzz Aldrin landed here in the lunar module Eagle. " +
                "Armstrong radioed: \"Houston, Tranquility Base here. The Eagle has landed.\"\n\n" +
                "When it was time to leave, the top half of Eagle (the ascent stage) blasted off, " +
                "using this gold-wrapped bottom half as its launch pad. The descent stage has stood here ever since.",
        ),
        ExhibitInfo(
            Exhibit.PLAQUE,
            "The plaque",
            "Fixed to the ladder leg",
            "\"HERE MEN FROM THE PLANET EARTH FIRST SET FOOT UPON THE MOON, JULY 1969, A.D. " +
                "WE CAME IN PEACE FOR ALL MANKIND.\"\n\n" +
                "It is signed by the three Apollo 11 astronauts, Neil Armstrong, Michael Collins and Buzz Aldrin, " +
                "and by President Richard Nixon. Collins never walked here: he stayed in orbit aboard Columbia, " +
                "waiting to take his crewmates home.",
        ),
        ExhibitInfo(
            Exhibit.FLAG,
            "The flag",
            "Planted during the moonwalk",
            "Armstrong and Aldrin set up a US flag here. A rod along the top held it out, " +
                "because there is no air on the Moon to make a flag fly.\n\n" +
                "You see it as it stood in 1969. As Eagle lifted off, Aldrin saw the engine blast knock it over, " +
                "so today it is probably lying in the dust, its colours faded by decades of harsh sunlight.",
        ),
        ExhibitInfo(
            Exhibit.LASER,
            "Laser Ranging Retroreflector",
            "Still working after more than 55 years",
            "A panel of 100 special mirrors that bounce light straight back to where it came from.\n\n" +
                "Observatories on Earth still fire lasers at it and time how long the light takes to return. " +
                "That is how we know the Moon is slowly drifting away from Earth, by about 3.8 centimetres a year.",
        ),
        ExhibitInfo(
            Exhibit.SEISMOMETER,
            "Passive Seismic Experiment",
            "A moonquake detector",
            "This solar-powered instrument listened for moonquakes and meteorite impacts, " +
                "and even picked up the astronauts' footsteps nearby.\n\n" +
                "It sent data back to Earth for about three weeks before it stopped responding.",
        ),
        ExhibitInfo(
            Exhibit.FOOTPRINTS,
            "The first footprints",
            "21 July 1969, 02:56 UTC",
            "Armstrong stepped off the footpad here and said: \"That's one small step for [a] man, " +
                "one giant leap for mankind.\"\n\n" +
                "The two astronauts spent about two and a half hours outside. With no wind or rain on the Moon, " +
                "their bootprints could last for a very long time.",
        ),
        ExhibitInfo(
            Exhibit.MEMORIAL,
            "Messages and memorials",
            "Left behind on purpose",
            "Before leaving, the crew left a small packet here: a silicon disc carrying goodwill messages " +
                "from leaders of 73 countries, a gold olive branch as a symbol of peace, " +
                "an Apollo 1 mission patch honouring the three astronauts who died in a 1967 fire, " +
                "and medals honouring the Soviet cosmonauts Yuri Gagarin and Vladimir Komarov.",
        ),
        ExhibitInfo(
            Exhibit.SIGN,
            "Why this place is protected",
            "Tranquility Base · Sea of Tranquility",
            "This is where people first set foot on another world, so it is treated like a museum.\n\n" +
                "In 2011 NASA published guidelines asking future missions to keep their distance from the Apollo landing sites. " +
                "In 2020 the United States passed the One Small Step to Protect Human Heritage in Space Act, " +
                "which turns those guidelines into rules for companies that work with NASA on the Moon.\n\n" +
                "Here in Moon Residence we do the same: look, learn, and stay behind the rope.",
        ),
    )

    fun byId(id: String) = all.firstOrNull { it.id == id }
}
