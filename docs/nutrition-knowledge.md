# Nutrition knowledge and test data

## Catalogue v1.0

`nutrition/app/knowledge/food_catalog.json` contains 20 plain ingredients. Each entry has a stable ID, a French label, aliases, composition-based allergen tags, diet flags, allowed units and indicative Moroccan availability and budget tags. The fields describe the ingredient form in the entry. A similarly named prepared dish, mixture or branded food can have different ingredients. Product labels and cross-contact need separate verification.

The allergen IDs use the FDA's nine major allergen groups as initial identifiers for this seed catalogue. Known allergies outside that taxonomy still need to fail closed in T05. This taxonomy does not establish Moroccan labeling rules. [FDA food allergy reference](https://www.fda.gov/food/nutrition-food-labeling-and-critical-foods/food-allergies)

A halal `candidate` is a plain ingredient considered for filtering. Product-level halal certification is outside the catalogue's scope. `requires_verification` marks items that need supplier or preparation details before conservative filtering can include them. Availability and budget flags are editorial seeds for tests. They carry no live price or stock data.

## Static advice v1.0

The three cards in `nutrition/app/knowledge/healthy_eating.json` summarize general guidance for adults in French. Each card points to its actual source ID. Their status remains `awaiting_professional_review`. T05 will determine when to expose general advice and when to use referral instead.

- Food variety and the preference for minimally processed foods. [WHO Healthy diet](https://www.who.int/news-room/fact-sheets/detail/healthy-diet)
- Adaptation to local availability and food preferences. [WHO and FAO joint statement](https://www.who.int/publications/i/item/9789240101876)

## Synthetic coverage

`nutrition/tests/fixtures/patients.json` is the versioned manifest for P01–P20. The 27 variants use the T03 synthetic request as their base and apply nested `request_patch` values. A value of null explicitly clears that field. `context` carries synthetic data for tests of provider behavior, catalogue filtering or backend ownership. `expected` records a later assertion and does not affect the request sent to the endpoint.

T04 validates the request fixtures, catalogue metadata and cross-references offline. T05 and later tasks will execute the eligibility and filtering outcomes, invalid provider output and retry scenarios, and authorization checks. At T04 the recommendation endpoint still returns 503 for well-formed requests.

## Local retrieval corpus v1.1

`nutrition/app/knowledge/retrieval_corpus.json` contains five source-checked French summaries for general adult education. Cards reference three sources. The records include the consultation date and reuse-policy links. The cards are short project-written summaries, with professional review still pending. Check the source-specific terms before redistributing the original texts. [WHO Healthy diet](https://www.who.int/news-room/fact-sheets/detail/healthy-diet) · [WHO/FAO joint statement](https://www.who.int/publications/i/item/9789240101876) · [FDA Food Allergies](https://www.fda.gov/food/nutrition-food-labeling-and-critical-foods/food-allergies)

The index tokenizes and normalizes French text, then calculates smoothed TF-IDF and cosine similarity over short cards. Term frequency measures relevance to a card and inverse document frequency reduces the effect of words common to many cards. The index is built locally when the synthetic demo is enabled. The initial calibration uses a minimum similarity of 0.15 and at most three hits, with card IDs breaking ties. No vector database or external query is required.

Only the approved objective, diet, budget and allergy categories enter the query. Screening and allergy status filter cards before scoring. The HTTP integration uses retrieved cards for `GENERAL_ONLY` responses and returns only the source IDs actually used, along with knowledge version `1.1`. When matching yields no hits, the service returns two neutral T04 cards with the original knowledge version `1.0`. Referral and mock-generated plans retain their existing paths.

The four reference queries for prevention, vegetarian eating, budget and allergy label checks each ranked the expected card first. These are curated engineering checks for the small corpus. They provide no evidence of clinical accuracy or broad retrieval performance.

## Composition estimates v1.0

`nutrition/app/knowledge/food_composition.json` contains 17 mappings to USDA FoodData Central SR Legacy records. The release is April 2018. The data file records the archive SHA-256, FDC record ID, original description, reference form and six values per 100 g. Data are published by USDA under CC0. [Download SR Legacy](https://fdc.nal.usda.gov/download-datasets/) · [USDA FoodData Central](https://fdc.nal.usda.gov/)

The extraction joins `food.csv.fdc_id` to `food_nutrient.csv.fdc_id`. Energy, protein, total fat, carbohydrate by difference, fiber and sodium use USDA nutrient IDs 1008, 1003, 1004, 1005, 1079 and 1093. They are reported in kcal, g, g, g, g and mg respectively. Each value is required for a record. Sources are reference foods rather than measurements of Moroccan products. Brown rice uses the long-grain reference and semolina uses the unenriched reference. Fresh sardines, generic yogurt with unspecified fat content, and plain almonds were left unmapped in this first subset.

Grams are used directly. For olive oil, `food_portion.csv` row 88667 gives 13.5 g per USDA tablespoon, using 15 mL as the nutrition-labeling tablespoon convention. For egg, row 88374 gives 50 g for one large edible raw egg. The calculated gram weights and portion row IDs appear in the evidence. Other volume or portion conversions require their own records. [USDA data](https://fdc.nal.usda.gov/download-datasets/) · [Tablespoon convention](https://www.law.cornell.edu/cfr/text/21/101.9)

For a covered ingredient, its nutrient contribution equals its weight in grams divided by 100, multiplied by the source value. Totals are summed and rounded to two decimal places. The scope is one meal and the referenced raw, dry or oil form before preparation. Cooking and water absorption are outside these estimates. No nutrient targets or therapeutic portions are calculated.
