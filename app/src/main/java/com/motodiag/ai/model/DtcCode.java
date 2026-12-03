package com.motodiag.ai.model;

import java.io.Serializable;

/** Basit DTC modeli — Sprint A mock / ileride parse çıktısı. */
public class DtcCode implements Serializable {
    private final String code;
    private final String shortDescription;
    private final String severity;

    public DtcCode(String code, String shortDescription, String severity) {
        this.code = code;
        this.shortDescription = shortDescription;
        this.severity = severity;
    }

    public String getCode() {
        return code;
    }

    public String getShortDescription() {
        return shortDescription;
    }

    public String getSeverity() {
        return severity;
    }
}