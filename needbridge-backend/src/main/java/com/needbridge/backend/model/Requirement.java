package com.needbridge.backend.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Requirement {
    private String id;
    private String category;
    private String itemName;
    private int requiredQuantity;
    private String unit;
    private int fulfilledQuantity;
    private int partialDelivered;
    private String location;
    private String notes;
    private String aiConfidence;
    private String aiExplanation;
}
