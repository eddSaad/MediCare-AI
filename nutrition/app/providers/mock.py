from app.providers.base import GenerationContext

MOCK_QUANTITIES = {"g": 100, "ml": 5, "portion": 1}


class MockProvider:
    name = "mock"
    model = "fixture-v1"

    async def generate(
        self, context: GenerationContext, schema: dict[str, object]
    ) -> dict[str, object]:
        """Return deterministic draft data without networking."""
        candidate_count = len(context.candidates)
        ingredient_count = min(2, candidate_count)
        days = []
        for day_index in range(context.day_count):
            meals = []
            for slot_index, slot in enumerate(context.slots):
                start = day_index * len(context.slots) + slot_index
                ingredients = []
                for offset in range(ingredient_count):
                    candidate = context.candidates[(start + offset) % candidate_count]
                    unit = candidate.units[0]
                    quantity = MOCK_QUANTITIES[unit]
                    maximum = candidate.demo_max_quantity_by_unit.get(unit)
                    if maximum is not None:
                        quantity = min(quantity, maximum)
                    ingredients.append(
                        {"food_id": candidate.food_id, "quantity": quantity, "unit": unit}
                    )
                meals.append({"slot": slot, "ingredients": ingredients})
            days.append({"day": day_index + 1, "meals": meals})
        return {"days": days}
