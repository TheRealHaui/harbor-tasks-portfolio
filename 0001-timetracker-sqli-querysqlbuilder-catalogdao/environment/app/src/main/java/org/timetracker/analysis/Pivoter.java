package org.timetracker.analysis;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Turns the long format (rowDims..., pivotValue, pivotSortKey, measure) into a cross table:
 * one row per combination of row dims, one column per pivot value, plus a total column
 * for additive measures.
 */
class Pivoter {

    static PivotResult pivot(List<ResultColumn> longColumns, List<List<Object>> longRows, Measure measure, int rowLimit) {
        int rowDimCount = longColumns.size() - 3;
        int pivotIdx = rowDimCount;
        int sortIdx = rowDimCount + 1;
        int valueIdx = rowDimCount + 2;

        // pivot values with their sort key
        Map<String, Object> pivotValues = new LinkedHashMap<>();
        for (List<Object> r : longRows) {
            pivotValues.putIfAbsent(String.valueOf(r.get(pivotIdx)), r.get(sortIdx));
        }
        List<String> pivotOrder = new ArrayList<>(pivotValues.keySet());
        pivotOrder.sort(Comparator.comparing(pivotValues::get, Pivoter::compareLoose));

        List<ResultColumn> columns = new ArrayList<>(longColumns.subList(0, rowDimCount));
        ColumnType valueType = measure.type();
        for (String pv : pivotOrder) {
            columns.add(new ResultColumn("P_" + pv, pv, valueType));
        }
        boolean withTotal = measure.additive();
        if (withTotal) {
            columns.add(new ResultColumn("TOTAL", "Total", valueType));
        }

        // rows arrive ordered by row dims (see QuerySqlBuilder), so consecutive grouping is enough
        Map<List<Object>, Object[]> rows = new LinkedHashMap<>();
        for (List<Object> r : longRows) {
            List<Object> key = new ArrayList<>(r.subList(0, rowDimCount));
            Object[] cells = rows.computeIfAbsent(key, k -> new Object[pivotOrder.size()]);
            cells[pivotOrder.indexOf(String.valueOf(r.get(pivotIdx)))] = r.get(valueIdx);
        }

        List<List<Object>> out = new ArrayList<>();
        Object[] columnSums = new Object[pivotOrder.size() + 1];
        for (Map.Entry<List<Object>, Object[]> row : rows.entrySet()) {
            if (out.size() >= rowLimit) {
                break;
            }
            List<Object> line = new ArrayList<>(row.getKey());
            Object rowTotal = null;
            for (int i = 0; i < pivotOrder.size(); i++) {
                Object v = row.getValue()[i];
                line.add(v);
                if (withTotal) {
                    rowTotal = add(rowTotal, v);
                    columnSums[i] = add(columnSums[i], v);
                }
            }
            if (withTotal) {
                line.add(rowTotal);
                columnSums[pivotOrder.size()] = add(columnSums[pivotOrder.size()], rowTotal);
            }
            out.add(line);
        }

        List<Object> totals = null;
        if (withTotal && rows.size() <= rowLimit) {
            totals = new ArrayList<>();
            for (int i = 0; i < rowDimCount; i++) {
                totals.add(i == 0 ? "Total" : null);
            }
            if (rowDimCount == 0) {
                // no row dimension: the single row already is the total
                totals = null;
            } else {
                for (int i = 0; i < pivotOrder.size(); i++) {
                    totals.add(columnSums[i]);
                }
                totals.add(columnSums[pivotOrder.size()]);
            }
        }
        return new PivotResult(columns, out, totals, rows.size() > rowLimit);
    }

    /** Adds two numbers coming from SQLite (Long or Double). Decimal values are rounded to 2 places. */
    static Object add(Object a, Object b) {
        if (b == null) return a;
        if (a == null) return b;
        if (a instanceof Long la && b instanceof Long lb) {
            return la + lb;
        }
        BigDecimal sum = new BigDecimal(a.toString()).add(new BigDecimal(b.toString()));
        return sum.setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static int compareLoose(Object a, Object b) {
        if (Objects.equals(a, b)) return 0;
        if (a == null) return -1;
        if (b == null) return 1;
        if (a instanceof Number na && b instanceof Number nb) {
            return Double.compare(na.doubleValue(), nb.doubleValue());
        }
        if (a.getClass() == b.getClass() && a instanceof Comparable ca) {
            return ca.compareTo(b);
        }
        return a.toString().compareTo(b.toString());
    }

    record PivotResult(List<ResultColumn> columns, List<List<Object>> rows, List<Object> totals, boolean truncated) {
    }
}
