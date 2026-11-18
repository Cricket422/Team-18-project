package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dto.SoftwareEntry;
import com.groupproject.hardwareapi.dto.SoftwareEntry.Platform;
import com.groupproject.hardwareapi.dto.SoftwareEntry.Requirements;
import com.groupproject.hardwareapi.model.AppRequirementRow;
import com.groupproject.hardwareapi.testing.UnitTest;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The wording built for the pipeline. The same strings are built by pipeline_source/software/import_software.py, so
 * if one of these expectations changes, change the Python too.
 */
@UnitTest
class SoftwareTextTest {

    private static final Map<String, String> NAMES = Map.of(
            "cpu-i5-8400", "Intel Core i5-8400 @ 2.80GHz", "cpu-ryzen-5-2600", "AMD Ryzen 5 2600",
            "gpu-gtx-1060", "GeForce GTX 1060", "gpu-rx-580", "Radeon RX 580");
    private static final Function<String, String> NAME_OF = NAMES::get;
    private static final Function<String, String> ID_OF = name -> NAMES.entrySet().stream()
            .filter(e -> e.getValue().equals(name)).map(Map.Entry::getKey).findFirst().orElse(null);

    private static Requirements cpu(List<String> ids, Integer cores, Boolean avx2) {
        return new Requirements(null, ids, cores, avx2, null, null, null, null, null, null, null, null);
    }

    private static Requirements gpu(List<String> ids, Integer directX, Boolean certified) {
        return new Requirements(null, null, null, null, null, null, ids, null, directX, certified, null, null);
    }

    @Test
    void cpuWording() {
        assertThat(SoftwareText.cpuText(cpu(List.of("cpu-i5-8400", "cpu-ryzen-5-2600"), 4, true), NAME_OF))
                .isEqualTo("Intel Core i5-8400 @ 2.80GHz or AMD Ryzen 5 2600, 4 cores, AVX2");
        assertThat(SoftwareText.cpuText(cpu(null, 8, null), NAME_OF)).isEqualTo("8 cores");
        assertThat(SoftwareText.cpuText(cpu(null, null, false), NAME_OF)).isNull();
        assertThat(SoftwareText.cpuText(null, NAME_OF)).isNull();
        Requirements text = new Requirements("Any 64-bit CPU", null, null, null, null, null, null, null, null, null,
                null, null);
        assertThat(SoftwareText.cpuText(text, NAME_OF)).isEqualTo("Any 64-bit CPU");
    }

    @Test
    void gpuWording() {
        assertThat(SoftwareText.gpuText(gpu(List.of("gpu-gtx-1060", "gpu-rx-580"), 12, true), NAME_OF))
                .isEqualTo("GeForce GTX 1060 or Radeon RX 580, DirectX 12, certified GPU");
        assertThat(SoftwareText.gpuText(gpu(null, 11, null), NAME_OF)).isEqualTo("DirectX 11");
        assertThat(SoftwareText.gpuText(gpu(null, null, null), NAME_OF)).isNull();
    }

    @Test
    void appleSiliconOnly_isAddedToTheVersions_once() {
        Platform mac = new Platform("macOS", "Native", "macOS 13 or later", null, true, null, null, null, null);
        assertThat(SoftwareText.osVersionsText(mac)).isEqualTo("macOS 13 or later (Apple silicon only)");
        Platform already = new Platform("macOS", "Native", "macOS 14 (Apple silicon only)", null, true, null, null,
                null, null);
        assertThat(SoftwareText.osVersionsText(already)).isEqualTo("macOS 14 (Apple silicon only)");
    }

    @Test
    void rows_oneForEachOs_sorted_withRequirementsOnlyWhereItRunsNatively() {
        Requirements min = new Requirements(null, List.of("cpu-i5-8400"), null, null, new BigDecimal("8"), null,
                null, null, null, null, new BigDecimal("4"), true);
        SoftwareEntry e = new SoftwareEntry("new", null, "Paint Studio", "Creative", "Desktop app", null,
                "https://example.com/app", List.of(
                new Platform("Windows", "Native", "Windows 10+", null, null, min, null, null, null),
                new Platform("macOS", "Not available", null, null, null, null, null, "No Mac version", null),
                new Platform("Linux", "Browser", "Any browser", null, null, null, null, null, "https://example.com/web")));
        List<AppRequirementRow> rows = SoftwareText.rows(e, NAME_OF);
        assertThat(rows).extracting(AppRequirementRow::os).containsExactly("Linux", "Windows", "macOS");
        assertThat(rows.get(0).sourceUrl()).isEqualTo("https://example.com/web");
        assertThat(rows.get(0).minRamGb()).isNull();
        assertThat(rows.get(1).minCpu()).isEqualTo("Intel Core i5-8400 @ 2.80GHz");
        assertThat(rows.get(1).minRamGb()).isEqualByComparingTo("8");
        assertThat(rows.get(1).sourceUrl()).isEqualTo("https://example.com/app");
        assertThat(rows.get(2).notes()).isEqualTo("No Mac version");

        // numbers compare by value
        AppRequirementRow w = rows.get(1);
        AppRequirementRow same = new AppRequirementRow(w.os(), w.availability(), w.osVersions(), w.minCpu(),
                new BigDecimal("8.00"), null, null, new BigDecimal("4.0"), null, null, null, null, null, null,
                w.sourceUrl());
        assertThat(SoftwareText.sameRows(List.of(rows.get(0), same, rows.get(2)), rows)).isTrue();
        assertThat(SoftwareText.sameRows(List.of(rows.get(0), rows.get(2)), rows)).isFalse();
        assertThat(SoftwareText.sameRows(List.of(rows.get(1), rows.get(0), rows.get(2)), rows)).isFalse();
    }

    @Test
    void readingWordingBack_givesThePartsWhenItCan() {
        SoftwareText.CpuFields cpu = SoftwareText.readCpu(
                "Intel Core i5-8400 @ 2.80GHz or AMD Ryzen 5 2600, 4 cores, AVX2", ID_OF);
        assertThat(cpu.componentIds()).containsExactly("cpu-i5-8400", "cpu-ryzen-5-2600");
        assertThat(cpu.cores()).isEqualTo(4);
        assertThat(cpu.avx2()).isTrue();
        assertThat(cpu.text()).isNull();

        assertThat(SoftwareText.readCpu("8 cores", ID_OF).cores()).isEqualTo(8);
        assertThat(SoftwareText.readCpu("4 cores with SSE4.2", ID_OF).text()).isEqualTo("4 cores with SSE4.2");
        assertThat(SoftwareText.readCpu("Intel Core i7-9700K", ID_OF).text()).isEqualTo("Intel Core i7-9700K");
        assertThat(SoftwareText.readCpu(null, ID_OF).text()).isNull();

        SoftwareText.GpuFields gpu = SoftwareText.readGpu("GeForce GTX 1060 or Radeon RX 580, DirectX 12, certified GPU",
                ID_OF);
        assertThat(gpu.componentIds()).containsExactly("gpu-gtx-1060", "gpu-rx-580");
        assertThat(gpu.directX()).isEqualTo(12);
        assertThat(gpu.certified()).isTrue();
        assertThat(SoftwareText.readGpu("DirectX 9 or later", ID_OF).text()).isEqualTo("DirectX 9 or later");
        assertThat(SoftwareText.readGpu("DirectX 11", ID_OF).directX()).isEqualTo(11);
    }
}
