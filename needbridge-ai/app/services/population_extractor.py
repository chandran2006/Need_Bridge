import re

from app.schemas.extraction import AffectedPopulation

FAMILY_PATTERN = (
    r"(?<!\w)(\d[\d,]*)\s*"
    r"(?:families|family|households|household|குடும்ப\S*|परिवार\S*)"
)
PEOPLE_PATTERN = (
    r"(?<!\w)(\d[\d,]*)\s*"
    r"(?:people|persons|person|individuals|residents|மக்க\S*|பேர்|लोग|व्यक्ति\S*|निवासी)"
)


def extract_population(text: str) -> AffectedPopulation:
    families = None
    people = None
    evidence = []

    family_match = re.search(FAMILY_PATTERN, text, flags=re.IGNORECASE)
    if family_match:
        families = int(family_match.group(1).replace(",", ""))
        evidence.append(family_match.group(0).strip())

    people_match = re.search(PEOPLE_PATTERN, text, flags=re.IGNORECASE)
    if people_match:
        people = int(people_match.group(1).replace(",", ""))
        evidence.append(people_match.group(0).strip())

    return AffectedPopulation(families=families, people=people, evidence=evidence)
