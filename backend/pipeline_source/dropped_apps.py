"""Apps dropped from the catalogue. add_benchmarks.py removes them; software/import_software.py won't re-add them.

Dropped 25 Oct 2026: the vendor publishes no current requirements we could confirm. Their app IDs are never reused
(ids/app_ids.csv), and the website keeps them as retired apps.
"""
DROPPED = ["World of Warcraft", "Battle.net", "Adobe Illustrator", "Signal Desktop", "GIMP", "Inkscape",
           "IBM SPSS Statistics", "Affinity", "Pro Tools", "GOG Galaxy", "Apple Music / iTunes", "Bitwarden",
           "Avast", "CCleaner", "ShareX"]
