package jenkins.plugins.linkedjobs.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.jenkins.plugins.casc.ConfigurationAsCode;
import io.jenkins.plugins.casc.misc.ConfiguredWithCode;
import io.jenkins.plugins.casc.misc.JenkinsConfiguredWithCodeRule;
import io.jenkins.plugins.casc.misc.junit.jupiter.WithJenkinsConfiguredWithCode;
import io.jenkins.plugins.casc.yaml.YamlSource;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

@WithJenkinsConfiguredWithCode
class GlobalSettingsJCasCTest {

    @Test
    @ConfiguredWithCode("configuration-as-code.yml")
    void loadsSampleConfiguration(JenkinsConfiguredWithCodeRule j) {
        GlobalSettings settings = GlobalSettings.get();
        assertTrue(settings.getDetailedView());
        assertTrue(settings.getDashboardOrphanedJobsDetailedView());
        assertTrue(settings.getShowSingleNodeJobs());
        assertFalse(settings.getShowLabellessJobs());
    }

    @Test
    @ConfiguredWithCode("configuration-as-code-all-false.yml")
    void loadsNonDefaultValuesAndExportsThem(JenkinsConfiguredWithCodeRule j) throws Exception {
        GlobalSettings settings = GlobalSettings.get();
        assertAllFalse(settings);

        String exported = labelLinkedJobsSection(export());
        assertEquals(
                String.join(
                        "\n",
                        "labellinkedjobs:",
                        "  labelLinkedJobs:",
                        "    dashboardOrphanedJobsDetailedView: false",
                        "    detailedView: false",
                        "    showLabellessJobs: false",
                        "    showSingleNodeJobs: false"),
                exported);

        // Round trip: change every value, then apply the exported YAML again.
        settings.setDetailedView(true);
        settings.setDashboardOrphanedJobsDetailedView(true);
        settings.setShowSingleNodeJobs(true);
        settings.setShowLabellessJobs(true);
        ConfigurationAsCode.get()
                .configureWith(YamlSource.of(new ByteArrayInputStream(exported.getBytes(StandardCharsets.UTF_8))));
        assertAllFalse(GlobalSettings.get());
    }

    private static void assertAllFalse(GlobalSettings settings) {
        assertFalse(settings.getDetailedView());
        assertFalse(settings.getDashboardOrphanedJobsDetailedView());
        assertFalse(settings.getShowSingleNodeJobs());
        assertFalse(settings.getShowLabellessJobs());
    }

    private static String export() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ConfigurationAsCode.get().export(out);
        return out.toString(StandardCharsets.UTF_8);
    }

    /** Returns the top-level {@code labellinkedjobs} block of an exported configuration. */
    private static String labelLinkedJobsSection(String yaml) {
        StringBuilder section = new StringBuilder();
        boolean inSection = false;
        for (String line : yaml.split("\\R")) {
            boolean topLevel = !line.isEmpty() && !Character.isWhitespace(line.charAt(0));
            if (topLevel) {
                inSection = line.equals("labellinkedjobs:");
            }
            if (inSection && !line.isBlank()) {
                if (section.length() > 0) {
                    section.append('\n');
                }
                section.append(line);
            }
        }
        return section.toString();
    }
}
