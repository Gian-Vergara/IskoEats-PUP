package com.iskoeats.foods;

import java.util.List;

public record MenuResponse(List<MenuVendorResponse> vendors, List<FoodResponse> foods) {
}
