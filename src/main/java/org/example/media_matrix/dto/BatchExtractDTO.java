package org.example.media_matrix.dto;

import java.util.List;

public class BatchExtractDTO {
    private List<String> docIds;
    private List<String> targetFields;

    public List<String> getDocIds() { return docIds; }
    public void setDocIds(List<String> docIds) { this.docIds = docIds; }
    public List<String> getTargetFields() { return targetFields; }
    public void setTargetFields(List<String> targetFields) { this.targetFields = targetFields; }
}