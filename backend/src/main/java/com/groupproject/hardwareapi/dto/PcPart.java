package com.groupproject.hardwareapi.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;
import java.util.List;

/**
 * A PC part for "build your own PC" (catalogue.part plus its type's table). Every part has an ID (BuildCores'
 * UUID), a name and a maker; each type adds what its compatibility checks need. A null number means "not known":
 * the checks answer "can't check" for it, never "fits".
 */
public sealed interface PcPart {

    /** Every part type, in the order a build lists them. */
    List<String> TYPES = List.of("cpu", "motherboard", "ram", "gpu", "psu", "case", "cooler", "storage");

    String partId();

    String name();

    String brand();

    /** The maker's product page, if known. */
    String makerUrl();

    /** False once a newer data release drops the part (it's kept for anything that saved it). */
    boolean active();

    /** "cpu", "motherboard", "ram", "gpu", "psu", "case", "cooler" or "storage". */
    @JsonProperty("partType")
    String partType();

    /**
     * @param componentId         the benchmarked CPU in catalogue.component (score, cores, threads)
     * @param integratedGraphics  null = none, so the build needs a graphics card
     */
    record Cpu(String partId, String name, String brand, String makerUrl, boolean active, String socket,
               String componentId, int tdpW, String microarchitecture, String coreFamily, String integratedGraphics)
            implements PcPart {
        public String partType() {
            return "cpu";
        }
    }

    /** @param sataPorts null = not known */
    record Motherboard(String partId, String name, String brand, String makerUrl, boolean active, String socket,
                       String chipset, String boardSize, String ramType, int ramSlots, int ramMaxGb,
                       Integer sataPorts) implements PcPart {
        public String partType() {
            return "motherboard";
        }
    }

    /** @param capacityGb sticks x stickGb */
    record Ram(String partId, String name, String brand, String makerUrl, boolean active, String ramType, int sticks,
               BigDecimal stickGb, BigDecimal capacityGb, int speedMts, Integer casLatency) implements PcPart {
        public String partType() {
            return "ram";
        }
    }

    /**
     * @param componentId  the benchmarked GPU in catalogue.component (score, memory)
     * @param slotWidth    expansion slots it covers; null = not known
     * @param pcie6Pin     power connectors it needs; all three null = not known
     */
    record Gpu(String partId, String name, String brand, String makerUrl, boolean active, String componentId,
               int tdpW, BigDecimal lengthMm, BigDecimal slotWidth, Integer pcie6Pin, Integer pcie8Pin,
               Integer pcie16Pin) implements PcPart {
        public String partType() {
            return "gpu";
        }
    }

    /** @param eps8Pin connectors it has; with pcie8Pin and pcie16Pin, all three null = not known */
    record Psu(String partId, String name, String brand, String makerUrl, boolean active, String psuSize,
               int wattage, String efficiency, String modular, Integer eps8Pin, Integer pcie8Pin, Integer pcie16Pin)
            implements PcPart {
        public String partType() {
            return "psu";
        }
    }

    /**
     * @param maxCoolerMm   null = not known
     * @param includedPsuW  null = no power supply included
     * @param boardSizes    the motherboard sizes it takes (at least one)
     * @param psuSizes      the power supply sizes it takes; empty = not known
     */
    record Case(String partId, String name, String brand, String makerUrl, boolean active, String caseStyle,
                BigDecimal maxGpuMm, BigDecimal maxCoolerMm, Integer includedPsuW, List<String> boardSizes,
                List<String> psuSizes) implements PcPart {
        public String partType() {
            return "case";
        }
    }

    /** @param heightMm air coolers only; radiatorMm water coolers only */
    record Cooler(String partId, String name, String brand, String makerUrl, boolean active, boolean waterCooled,
                  BigDecimal heightMm, BigDecimal radiatorMm, List<String> sockets) implements PcPart {
        public String partType() {
            return "cooler";
        }
    }

    /**
     * @param driveSize  "2.5in", "3.5in" or "M.2"
     * @param m2Length   M.2 drives only, e.g. "2280"
     * @param bus        "SATA" or "NVMe"
     */
    record Storage(String partId, String name, String brand, String makerUrl, boolean active, String storageType,
                   String driveSize, String m2Length, String bus, int capacityGb) implements PcPart {
        public String partType() {
            return "storage";
        }
    }
}
