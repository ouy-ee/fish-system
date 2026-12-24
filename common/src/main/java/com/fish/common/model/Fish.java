package com.fish.common.model;

public class Fish {
    private String id;
    private String nameCn;
    private String scientificName;
    private String family;
    private String habitat;
    private Double maxLengthCm;
    private String sourceRef;
    private String description;

    // Getter 和 Setter

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getNameCn() {
        return nameCn;
    }

    public void setNameCn(String nameCn) {
        this.nameCn = nameCn;
    }

    public String getScientificName() {
        return scientificName;
    }

    public void setScientificName(String scientificName) {
        this.scientificName = scientificName;
    }

    public String getFamily() {
        return family;
    }

    public void setFamily(String family) {
        this.family = family;
    }

    public String getHabitat() {
        return habitat;
    }

    public void setHabitat(String habitat) {
        this.habitat = habitat;
    }

    public Double getMaxLengthCm() {
        return maxLengthCm;
    }

    public void setMaxLengthCm(Double maxLengthCm) {
        this.maxLengthCm = maxLengthCm;
    }

    public String getSourceRef() {
        return sourceRef;
    }

    public void setSourceRef(String sourceRef) {
        this.sourceRef = sourceRef;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }
}
