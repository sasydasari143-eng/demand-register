package com.example.demandregistersearch;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class DemandErrorReport<T> {
    static final class Row<T> {
        final T record;
        final String house;
        final String owner;
        final BigDecimal tax;

        Row(T record, String house, String owner, String tax) {
            this.record = record;
            this.house = houseKey(house);
            this.owner = Normalizer.normalize(owner, Normalizer.Form.NFC).toLowerCase(Locale.ROOT)
                    .replaceAll("[^\\p{L}\\p{M}\\p{N}]+", " ").trim();
            this.tax = parseTax(tax);
        }
    }

    static final class Side<T> {
        int count;
        final Map<String, List<Row<T>>> houses = new LinkedHashMap<>();
        final Map<String, List<Row<T>>> owners = new LinkedHashMap<>();
        final Map<String, List<Row<T>>> pairs = new LinkedHashMap<>();

        void add(Row<T> row) {
            count++;
            addTo(houses, row.house, row);
            addTo(owners, row.owner, row);
            if (!row.house.isEmpty() && !row.owner.isEmpty()) addTo(pairs, row.house + "|" + row.owner, row);
        }

        List<List<Row<T>>> groups(boolean byHouse) {
            List<List<Row<T>>> result = new ArrayList<>();
            for (List<Row<T>> group : (byHouse ? houses : owners).values()) {
                if (group.size() < 2) continue;
                if (byHouse) {
                    result.add(group);
                } else {
                    Set<String> houseNumbers = new HashSet<>();
                    for (Row<T> row : group) if (!row.house.isEmpty()) houseNumbers.add(row.house);
                    if (houseNumbers.size() >= 2) result.add(group);
                }
            }
            return result;
        }

        private void addTo(Map<String, List<Row<T>>> index, String key, Row<T> row) {
            if (!key.isEmpty()) index.computeIfAbsent(key, ignored -> new ArrayList<>()).add(row);
        }
    }

    static final class Pair<T> {
        final Row<T> online;
        final Row<T> offline;

        Pair(Row<T> online, Row<T> offline) {
            this.online = online;
            this.offline = offline;
        }
    }

    final Side<T> online = new Side<>();
    final Side<T> offline = new Side<>();
    final List<Pair<T>> onlineHigh = new ArrayList<>();
    final List<Pair<T>> offlineHigh = new ArrayList<>();
    int missingHouse;
    int missingOwner;
    int missingTax;
    int unknownType;
    int matched;
    int ambiguous;
    int unreadablePairs;
    int equal;

    void add(String type, Row<T> row) {
        if (row.house.isEmpty()) missingHouse++;
        if (row.owner.isEmpty()) missingOwner++;
        if (row.tax == null) missingTax++;
        if ("Online".equals(type)) online.add(row);
        else if ("Offline".equals(type)) offline.add(row);
        else unknownType++;
    }

    void compare() {
        for (Map.Entry<String, List<Row<T>>> entry : online.pairs.entrySet()) {
            List<Row<T>> other = offline.pairs.get(entry.getKey());
            if (other == null) continue;
            matched++;
            if (entry.getValue().size() != 1 || other.size() != 1) {
                ambiguous++;
                continue;
            }
            Row<T> onlineRow = entry.getValue().get(0);
            Row<T> offlineRow = other.get(0);
            if (onlineRow.tax == null || offlineRow.tax == null) {
                unreadablePairs++;
                continue;
            }
            int difference = onlineRow.tax.compareTo(offlineRow.tax);
            if (difference == 0) equal++;
            else (difference > 0 ? onlineHigh : offlineHigh).add(new Pair<>(onlineRow, offlineRow));
        }
    }

    static String houseKey(String value) {
        if (value == null) return "";
        return Normalizer.normalize(value, Normalizer.Form.NFC).toLowerCase(Locale.ROOT)
                .replaceAll("[\u2010-\u2015\u2212]", "-").replaceAll("[\\p{Z}\\s]+", "");
    }

    private static BigDecimal parseTax(String value) {
        String numeric = value.replaceAll("[,₹\\p{Z}\\s]", "").replaceFirst("(?i)^rs\\.?", "");
        try {
            return new BigDecimal(numeric);
        } catch (NumberFormatException unreadable) {
            return null;
        }
    }
}
