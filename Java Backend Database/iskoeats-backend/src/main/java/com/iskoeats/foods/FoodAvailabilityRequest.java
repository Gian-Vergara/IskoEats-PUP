package com.iskoeats.foods;

import jakarta.validation.constraints.NotNull;

public record FoodAvailabilityRequest(@NotNull Boolean on) {
}
