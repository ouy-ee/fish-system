package com.fish.client.ui.model;

import com.fish.common.model.Fish;

import javax.swing.table.AbstractTableModel;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 鱼类结果表格模型，直接使用 common.Fish，不在客户端重新定义数据模型。
 *
 * <p>maxLengthCm 为空时显示“未知”，避免出现 "null" 等异常文本。</p>
 */
public class FishTableModel extends AbstractTableModel {

    private static final String[] COLUMN_NAMES = {
            "编号", "中文名", "学名", "所属科", "生境", "最大体长(cm)"
    };

    public static final String UNKNOWN_LENGTH = "未知";

    private List<Fish> fishList = Collections.emptyList();

    /** 替换表格数据；传入 null 等同于清空。 */
    public void setFishList(List<Fish> fishList) {
        this.fishList = fishList == null ? Collections.emptyList() : new ArrayList<>(fishList);
        fireTableDataChanged();
    }

    public List<Fish> getFishList() {
        return Collections.unmodifiableList(fishList);
    }

    public Fish getFishAt(int rowIndex) {
        if (rowIndex < 0 || rowIndex >= fishList.size()) {
            return null;
        }
        return fishList.get(rowIndex);
    }

    @Override
    public int getRowCount() {
        return fishList.size();
    }

    @Override
    public int getColumnCount() {
        return COLUMN_NAMES.length;
    }

    @Override
    public String getColumnName(int column) {
        return COLUMN_NAMES[column];
    }

    @Override
    public Class<?> getColumnClass(int columnIndex) {
        return String.class;
    }

    @Override
    public Object getValueAt(int rowIndex, int columnIndex) {
        Fish fish = fishList.get(rowIndex);
        return switch (columnIndex) {
            case 0 -> nullToEmpty(fish.getId());
            case 1 -> nullToEmpty(fish.getNameCn());
            case 2 -> nullToEmpty(fish.getScientificName());
            case 3 -> nullToEmpty(fish.getFamily());
            case 4 -> nullToEmpty(fish.getHabitat());
            case 5 -> fish.getMaxLengthCm() == null
                    ? UNKNOWN_LENGTH : String.valueOf(fish.getMaxLengthCm());
            default -> "";
        };
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
