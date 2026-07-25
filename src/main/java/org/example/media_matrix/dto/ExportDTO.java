package org.example.media_matrix.dto;

import java.util.List;
import java.util.Map;

public class ExportDTO {
    private List<Map<String, Object>> dataList;
    private List<String> fields;

    public List<Map<String, Object>> getDataList() { return dataList; }
    public void setDataList(List<Map<String, Object>> dataList) { this.dataList = dataList; }
    public List<String> getFields() { return fields; }
    public void setFields(List<String> fields) { this.fields = fields; }
}