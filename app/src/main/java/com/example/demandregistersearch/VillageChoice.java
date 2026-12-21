package com.example.demandregistersearch;

import org.json.JSONException;
import org.json.JSONObject;

final class VillageChoice {
    static JSONObject report(VillageMatch.Ambiguous choice) {
        try {
            return new JSONObject().put("gpChoices", new JSONObject(choice.options));
        } catch (JSONException invalid) {
            throw new IllegalStateException(invalid);
        }
    }
}
