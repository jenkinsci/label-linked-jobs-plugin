/*
 * The MIT License
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is furnished
 * to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 */

package jenkins.plugins.linkedjobs.actions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import hudson.ExtensionList;
import hudson.model.AbstractProject;
import hudson.model.FreeStyleProject;
import hudson.model.Label;
import hudson.model.ParametersDefinitionProperty;
import hudson.plugins.parameterizedtrigger.BlockableBuildTriggerConfig;
import hudson.plugins.parameterizedtrigger.TriggerBuilder;
import java.lang.reflect.Proxy;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import jenkins.plugins.linkedjobs.model.JobsGroup;
import jenkins.plugins.linkedjobs.model.LabelAtomData;
import jenkins.plugins.linkedjobs.model.NodeData;
import jenkins.plugins.linkedjobs.model.TriggeredJob;
import net.sf.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.jvnet.hudson.test.JenkinsRule;
import org.jvnet.hudson.test.MockFolder;
import org.jvnet.hudson.test.junit.jupiter.WithJenkins;
import org.jvnet.jenkins.plugins.nodelabelparameter.LabelParameterDefinition;
import org.jvnet.jenkins.plugins.nodelabelparameter.parameterizedtrigger.NodeLabelBuildParameter;
import org.kohsuke.stapler.StaplerRequest2;

@WithJenkins
class LabelDashboardActionTest {
    @Test
    void refreshBeforeReadingLabelsOutsideHttpRequest(JenkinsRule j) throws Exception {
        var action = ExtensionList.lookupSingleton(LabelDashboardAction.class);
        var job = j.createFreeStyleProject("build");
        job.setAssignedLabel(j.jenkins.getLabel("linux"));
        assertTrue(action.getRefresh());
        assertEquals("linux", action.getLabelsData().get(0).getLabel());

        job.setAssignedLabel(j.jenkins.getLabel("windows"));
        assertTrue(action.getRefresh());
        assertEquals("windows", action.getLabelsData().get(0).getLabel());
    }

    @Test
    void dashboardOutput(JenkinsRule j) throws Exception {
        var scans = new AtomicInteger();
        j.jenkins.getActions().add(new LabelDashboardAction() {
            @Override
            public String getUrlName() {
                return "counted-dashboard";
            }

            @Override
            List<AbstractProject> collectJobs() {
                scans.incrementAndGet();
                return super.collectJobs();
            }
        });
        try (var client = j.createWebClient()) {
            String empty = client.goTo("counted-dashboard/api/json", "application/json")
                    .getWebResponse()
                    .getContentAsString();
            assertEquals(1, scans.getAndSet(0));
            var emptyData = JSONObject.fromObject(empty);
            assertTrue(emptyData.getJSONArray("labels").isEmpty());
            var emptyNodes = emptyData.getJSONArray("nodes");
            assertEquals(1, emptyNodes.size());
            assertEquals("label/built-in/", emptyNodes.getJSONObject(0).getString("labelURL"));
            assertTrue(emptyNodes.getJSONObject(0).getJSONArray("jobs").isEmpty());

            j.createFreeStyleProject("missing-agent").setAssignedLabel(j.jenkins.getLabel("unavailable"));
            j.createFreeStyleProject("no-label");
            String page = client.goTo("counted-dashboard/").asNormalizedText();
            assertEquals(1, scans.getAndSet(0));
            assertTrue(page.contains("unavailable"));
            assertTrue(page.contains("missing-agent"));
            assertTrue(page.contains("no-label"));

            String api = client.goTo("counted-dashboard/api/json", "application/json")
                    .getWebResponse()
                    .getContentAsString();
            assertEquals(1, scans.get());
            var data = JSONObject.fromObject(api);
            var labels = data.getJSONArray("labels");
            assertEquals(1, labels.size());
            var label = labels.getJSONObject(0);
            assertEquals("unavailable", label.getString("label"));
            assertEquals(0, label.getInt("nodesCount"));
            assertEquals(
                    "missing-agent", label.getJSONArray("jobs").getJSONObject(0).getString("name"));

            var nodes = data.getJSONArray("nodes");
            assertEquals(1, nodes.size());
            var controller = nodes.getJSONObject(0);
            assertEquals("label/built-in/", controller.getString("labelURL"));
            assertEquals(
                    "no-label", controller.getJSONArray("jobs").getJSONObject(0).getString("name"));
        }
    }

    @Test
    void emptyDashboardDoesNotRefreshTwice(JenkinsRule j) {
        class EmptyDashboard extends LabelDashboardAction {
            int refreshes;

            @Override
            public boolean getRefresh() {
                refreshes++;
                return true;
            }

            @Override
            public List<LabelAtomData> getLabelsData() {
                return List.of();
            }

            @Override
            public Collection<NodeData> getNodesData() {
                return List.of();
            }
        }

        var dashboard = new EmptyDashboard();
        dashboard.getApi();
        assertEquals(1, dashboard.refreshes);
    }

    @Test
    void keepsDashboardScansSeparateBetweenRequests(JenkinsRule j) throws Exception {
        FreeStyleProject first = j.createFreeStyleProject("first");
        first.addProperty(new ParametersDefinitionProperty(new LabelParameterDefinition("NODE", "", "linux")));
        LabelDashboardAction dashboard = new LabelDashboardAction();
        StaplerRequest2 firstRequest = requestWithAttributes();
        StaplerRequest2 secondRequest = requestWithAttributes();
        var firstScan = dashboard.jobData(firstRequest);

        FreeStyleProject second = j.createFreeStyleProject("second");
        second.addProperty(new ParametersDefinitionProperty(new LabelParameterDefinition("NODE", "", "linux")));
        var secondScan = dashboard.jobData(secondRequest);

        assertNotSame(firstScan, secondScan);
        assertSame(firstScan, dashboard.jobData(firstRequest));
        assertEquals(List.of(first), firstScan.defaults.get(j.jenkins.getLabel("linux")));
        assertEquals(2, secondScan.defaults.get(j.jenkins.getLabel("linux")).size());
    }

    private StaplerRequest2 requestWithAttributes() {
        var attributes = new HashMap<String, Object>();
        return (StaplerRequest2) Proxy.newProxyInstance(
                StaplerRequest2.class.getClassLoader(),
                new Class<?>[] {StaplerRequest2.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getAttribute" -> attributes.get(args[0]);
                    case "setAttribute" -> {
                        attributes.put((String) args[0], args[1]);
                        yield null;
                    }
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }

    @Test
    void excludesDisabledJobsFromSingleNodeWarnings(JenkinsRule j) throws Exception {
        j.createSlave("sole-agent", "sole-label", null);
        FreeStyleProject enabled = j.createFreeStyleProject("enabled");
        FreeStyleProject disabled = j.createFreeStyleProject("disabled");
        enabled.setAssignedLabel(Label.get("sole-label"));
        disabled.setAssignedLabel(Label.get("sole-label"));
        disabled.disable();
        disabled.addProperty(new ParametersDefinitionProperty(new LabelParameterDefinition("NODE", "", "sole-label")));
        FreeStyleProject trigger = j.createFreeStyleProject("trigger");
        trigger.getBuildersList()
                .add(new TriggerBuilder(new BlockableBuildTriggerConfig(
                        disabled.getName(), null, List.of(new NodeLabelBuildParameter("NODE", "sole-label")))));

        LabelDashboardAction dashboard = new LabelDashboardAction();
        dashboard.getRefresh();
        var agent = dashboard.getSingleNodeJobs().stream()
                .filter(node -> node.getName().equals("sole-agent"))
                .findFirst()
                .orElseThrow();

        assertEquals(List.of(enabled), agent.getJobs());
        assertEquals(0, agent.getTriggeredJobsCount());
        assertEquals(List.of(), agent.getJobsWithLabelDefaultValue());
    }

    @Test
    void excludesNonmatchingSelfLabelExpressionsFromAgentJobs(JenkinsRule j) throws Exception {
        j.createSlave("agent-a", "linux", null);
        FreeStyleProject matching = j.createFreeStyleProject("matching");
        matching.setAssignedLabel(Label.get("agent-a && linux"));
        FreeStyleProject excluded = j.createFreeStyleProject("excluded");
        excluded.setAssignedLabel(Label.get("agent-a && windows"));
        FreeStyleProject negated = j.createFreeStyleProject("negated");
        negated.setAssignedLabel(Label.get("!agent-a"));

        FreeStyleProject parameterized = j.createFreeStyleProject("parameterized");
        parameterized.addProperty(
                new ParametersDefinitionProperty(new LabelParameterDefinition("NODE", "", "agent-a && windows")));
        FreeStyleProject trigger = j.createFreeStyleProject("trigger");
        trigger.getBuildersList()
                .add(new TriggerBuilder(new BlockableBuildTriggerConfig(
                        parameterized.getName(),
                        null,
                        List.of(new NodeLabelBuildParameter("NODE", "agent-a && windows")))));

        var agent = new LabelDashboardAction()
                .getNodesData().stream()
                        .filter(node -> node.getName().equals("agent-a"))
                        .findFirst()
                        .orElseThrow();

        assertEquals(List.of(matching), agent.getJobs());
        assertEquals(List.of(), agent.getJobsWithLabelDefaultValue());
        assertEquals(0, agent.getTriggeredJobsCount());
    }

    @Test
    void excludesDisabledTargetsFromOrphanWarnings(JenkinsRule j) throws Exception {
        FreeStyleProject target = j.createFreeStyleProject("target");
        target.addProperty(new ParametersDefinitionProperty(new LabelParameterDefinition("NODE", "", "missing")));
        FreeStyleProject trigger = j.createFreeStyleProject("trigger");
        trigger.getBuildersList()
                .add(new TriggerBuilder(new BlockableBuildTriggerConfig(
                        target.getName(), null, List.of(new NodeLabelBuildParameter("NODE", "missing")))));
        target.makeDisabled(true);

        LabelDashboardAction dashboard = new LabelDashboardAction();
        dashboard.getRefresh();
        org.junit.jupiter.api.Assertions.assertTrue(
                dashboard.getOrphanedTriggeredJobs().isEmpty());
        org.junit.jupiter.api.Assertions.assertTrue(
                dashboard.getOrphanedDefaultValueJobs().isEmpty());

        target.makeDisabled(false);
        dashboard.getRefresh();
        assertEquals(1, dashboard.getOrphanedTriggeredJobs().size());
        assertEquals(1, dashboard.getOrphanedDefaultValueJobs().size());
    }

    @Test
    void disabledTriggersDoNotProduceOrphanWarnings(JenkinsRule j) throws Exception {
        FreeStyleProject target = j.createFreeStyleProject("target");
        FreeStyleProject disabled = j.createFreeStyleProject("disabled");
        disabled.getBuildersList()
                .add(new TriggerBuilder(new BlockableBuildTriggerConfig(
                        target.getName(), null, List.of(new NodeLabelBuildParameter("NODE", "missing-label")))));
        disabled.makeDisabled(true);

        LabelDashboardAction dashboard = new LabelDashboardAction();
        assertEquals(List.of(), dashboard.getOrphanedTriggeredJobs());

        disabled.makeDisabled(false);
        assertEquals(
                List.of(disabled),
                dashboard.getOrphanedTriggeredJobs().getFirst().getTriggeringJobs());
    }

    @Test
    void filtersDisabledJobsFromEachGroupWithoutRemovingEnabledTargets(JenkinsRule j) throws Exception {
        FreeStyleProject enabled = j.createFreeStyleProject("enabled");
        FreeStyleProject disabled = j.createFreeStyleProject("disabled");
        disabled.disable();
        JobsGroup group = new JobsGroup(Label.get("linux"));
        group.addJob(enabled);
        group.addJob(disabled);
        group.addTriggeredJobs(List.of(new TriggeredJob(enabled, disabled), new TriggeredJob(disabled, enabled)));
        group.addJobsWithDefaultValue(List.of(enabled, disabled));

        group.removeDisabledJobs();

        assertEquals(List.of(enabled), group.getJobs());
        assertEquals(1, group.getTriggeredJobsCount());
        assertSame(enabled, group.getTriggeredJobs().getFirst().getTriggeredJob());
        assertEquals(List.of(enabled), group.getJobsWithLabelDefaultValue());
    }

    @Test
    void removesGroupsContainingOnlyDisabledJobs(JenkinsRule j) throws Exception {
        FreeStyleProject disabled = j.createFreeStyleProject("disabled");
        disabled.disable();
        JobsGroup group = new JobsGroup(Label.get("linux"));
        group.addJob(disabled);

        group.removeDisabledJobs();

        org.junit.jupiter.api.Assertions.assertTrue(group.isEmpty());
    }

    @Test
    void combinesTriggersForTheSameOrphanedTargetAcrossLabels(JenkinsRule j) throws Exception {
        FreeStyleProject target = j.createFreeStyleProject("target");
        FreeStyleProject first = j.createFreeStyleProject("first");
        FreeStyleProject second = j.createFreeStyleProject("second");
        first.getBuildersList()
                .add(new TriggerBuilder(new BlockableBuildTriggerConfig(
                        target.getName(), null, List.of(new NodeLabelBuildParameter("NODE", "missing-a")))));
        second.getBuildersList()
                .add(new TriggerBuilder(new BlockableBuildTriggerConfig(
                        target.getName(), null, List.of(new NodeLabelBuildParameter("NODE", "missing-b")))));

        LabelDashboardAction dashboard = new LabelDashboardAction();
        dashboard.getRefresh();
        var orphaned = dashboard.getOrphanedTriggeredJobs();
        assertEquals(1, orphaned.size());
        assertSame(target, orphaned.getFirst().getTriggeredJob());
        assertEquals(List.of(first, second), orphaned.getFirst().getTriggeringJobs());
    }

    @Test
    void groupsJobsOnceWhenSeveralLabelsMatchTheSameAgent(JenkinsRule j) throws Exception {
        j.createSlave("agent", "linux x64", null);
        FreeStyleProject target = j.createFreeStyleProject("target");
        target.addProperty(new ParametersDefinitionProperty(
                new LabelParameterDefinition("OS", "", "linux"), new LabelParameterDefinition("ARCH", "", "x64")));
        FreeStyleProject first = j.createFreeStyleProject("first");
        FreeStyleProject second = j.createFreeStyleProject("second");
        first.getBuildersList()
                .add(new TriggerBuilder(new BlockableBuildTriggerConfig(
                        target.getName(), null, List.of(new NodeLabelBuildParameter("NODE", "linux")))));
        second.getBuildersList()
                .add(new TriggerBuilder(new BlockableBuildTriggerConfig(
                        target.getName(), null, List.of(new NodeLabelBuildParameter("NODE", "x64")))));

        LabelDashboardAction dashboard = new LabelDashboardAction();
        dashboard.getRefresh();
        var agent = dashboard.getSingleNodeJobs().stream()
                .filter(node -> node.getName().equals("agent"))
                .findFirst()
                .orElseThrow();
        assertEquals(List.of(target), agent.getJobsWithLabelDefaultValue());
        assertEquals(1, agent.getTriggeredJobsCount());
        assertSame(target, agent.getTriggeredJobs().getFirst().getTriggeredJob());
        assertEquals(List.of(first, second), agent.getTriggeredJobs().getFirst().getTriggeringJobs());
    }

    @Test
    void resolvesRelativeJobNamesInTheTriggeringFolder(JenkinsRule j) throws Exception {
        j.createFreeStyleProject("target");
        MockFolder team = j.createFolder("team");
        FreeStyleProject target = team.createProject(FreeStyleProject.class, "target");
        FreeStyleProject trigger = team.createProject(FreeStyleProject.class, "trig");
        trigger.getBuildersList()
                .add(new TriggerBuilder(new BlockableBuildTriggerConfig(
                        "target", null, List.of(new NodeLabelBuildParameter("NODE", "missing-label")))));

        LabelDashboardAction dashboard = new LabelDashboardAction();
        dashboard.getRefresh();
        var orphaned = dashboard.getOrphanedTriggeredJobs();
        assertEquals(1, orphaned.size());
        assertSame(target, orphaned.getFirst().getTriggeredJob());
        assertEquals(List.of(trigger), orphaned.getFirst().getTriggeringJobs());
    }

    @Test
    void findsOrphanedSingleAgentAndLabellessJobs(JenkinsRule j) throws Exception {
        j.createSlave("agent", "linux", null);
        FreeStyleProject free = j.createFreeStyleProject("free");
        FreeStyleProject orphan = j.createFreeStyleProject("orphan");
        orphan.setAssignedLabel(j.jenkins.getLabel("missing"));
        FreeStyleProject single = j.createFreeStyleProject("single");
        single.setAssignedLabel(j.jenkins.getLabel("linux"));

        LabelDashboardAction dashboard = new LabelDashboardAction();
        dashboard.getRefresh();

        assertEquals(List.of(free), dashboard.getJobsWithNoLabels());
        assertEquals(List.of(orphan), dashboard.getOrphanedJobs());
        var nodes = dashboard.getSingleNodeJobs();
        assertEquals(1, nodes.size());
        assertEquals("agent", nodes.get(0).getName());
        assertEquals(List.of(single), nodes.get(0).getJobs());
    }

    @Test
    void cloudLabelIsNotOrphaned(JenkinsRule j) throws Exception {
        j.jenkins.clouds.add(new NodesWithoutExecutorsTest.TestCloud(false) {
            @Override
            public boolean canProvision(CloudState state) {
                return Label.get("cloudy").equals(state.getLabel());
            }
        });
        FreeStyleProject job = j.createFreeStyleProject("job");
        job.setAssignedLabel(j.jenkins.getLabel("cloudy"));

        LabelDashboardAction dashboard = new LabelDashboardAction();
        dashboard.getRefresh();

        assertTrue(dashboard.getOrphanedJobs().isEmpty());
        assertEquals(1, dashboard.getLabelsData().get(0).getCloudsCount());
    }

    @Test
    void reportsOrphanedLabelParameterDefaults(JenkinsRule j) throws Exception {
        FreeStyleProject job = j.createFreeStyleProject("job");
        job.addProperty(new ParametersDefinitionProperty(new LabelParameterDefinition("OS", "", "missing")));

        LabelDashboardAction dashboard = new LabelDashboardAction();
        dashboard.getRefresh();

        assertEquals(List.of(job), List.copyOf(dashboard.getOrphanedDefaultValueJobs()));
    }

    @Test
    void apiListsJobsAndTriggeredJobs(JenkinsRule j) throws Exception {
        j.createSlave("agent", "linux", null);
        FreeStyleProject target = j.createFreeStyleProject("target");
        target.setAssignedLabel(j.jenkins.getLabel("linux"));
        FreeStyleProject trigger = j.createFreeStyleProject("trigger");
        trigger.getBuildersList()
                .add(new TriggerBuilder(new BlockableBuildTriggerConfig(
                        target.getName(), null, List.of(new NodeLabelBuildParameter("NODE", "linux")))));

        var label = j.getJSON("labelsdashboard/api/json")
                .getJSONObject()
                .getJSONArray("labels")
                .getJSONObject(0);

        assertEquals("linux", label.getString("label"));
        assertEquals(1, label.getInt("jobsCount"));
        assertEquals(1, label.getInt("triggeredJobsCount"));
    }

    @Test
    void enabledOnlyOmitsLabelsUsedOnlyByDisabledJobs(JenkinsRule j) throws Exception {
        j.createSlave("agent", "configured", null);
        var disabled = j.createFreeStyleProject("disabled");
        disabled.setAssignedLabel(Label.get("disabled-only"));
        disabled.disable();
        var configured = j.createFreeStyleProject("configured-job");
        configured.setAssignedLabel(Label.get("configured"));
        configured.disable();

        var all = j.getJSON("labelsdashboard/api/json")
                .getJSONObject()
                .getJSONArray("labels")
                .toString();
        var filtered = j.getJSON("labelsdashboard/api/json?enabledOnly=true")
                .getJSONObject()
                .getJSONArray("labels")
                .toString();

        assertTrue(all.contains("disabled-only"));
        assertFalse(filtered.contains("disabled-only"));
        assertTrue(filtered.contains("configured"));
    }

    @Test
    void apiEnabledOnlyFiltersDisabledTargetsAcrossJobCategories(JenkinsRule j) throws Exception {
        j.createSlave("agent", "linux", null);
        FreeStyleProject enabled = j.createFreeStyleProject("enabled");
        enabled.setAssignedLabel(Label.get("linux"));
        FreeStyleProject disabled = j.createFreeStyleProject("disabled");
        disabled.setAssignedLabel(Label.get("linux"));
        disabled.addProperty(new ParametersDefinitionProperty(new LabelParameterDefinition("NODE", "", "linux")));
        disabled.disable();
        FreeStyleProject trigger = j.createFreeStyleProject("trigger");
        trigger.getBuildersList()
                .add(new TriggerBuilder(new BlockableBuildTriggerConfig(
                        disabled.getName(), null, List.of(new NodeLabelBuildParameter("NODE", "linux")))));

        var all = findApiLabel(j, "labelsdashboard/api/json", "linux");
        assertEquals(2, all.getInt("jobsCount"));
        assertEquals(1, all.getInt("triggeredJobsCount"));
        assertEquals(1, all.getInt("jobsWithLabelDefaultValueCount"));

        var filtered = findApiLabel(j, "labelsdashboard/api/json?enabledOnly=true", "linux");
        assertEquals(1, filtered.getInt("jobsCount"));
        assertEquals(0, filtered.getInt("triggeredJobsCount"));
        assertEquals(0, filtered.getInt("jobsWithLabelDefaultValueCount"));
    }

    @Test
    void apiEnabledOnlyOmitsEnabledTargetsWithOnlyDisabledTriggerSources(JenkinsRule j) throws Exception {
        j.createSlave("agent", "linux", null);
        FreeStyleProject target = j.createFreeStyleProject("target");
        target.setAssignedLabel(Label.get("linux"));
        FreeStyleProject disabledTrigger = j.createFreeStyleProject("disabled-trigger");
        disabledTrigger
                .getBuildersList()
                .add(new TriggerBuilder(new BlockableBuildTriggerConfig(
                        target.getName(), null, List.of(new NodeLabelBuildParameter("NODE", "linux")))));
        disabledTrigger.disable();

        var all = findApiLabel(j, "labelsdashboard/api/json", "linux");
        assertEquals(1, all.getInt("triggeredJobsCount"));

        var enabledOnly = findApiLabel(j, "labelsdashboard/api/json?enabledOnly=true", "linux");
        assertEquals(0, enabledOnly.getInt("triggeredJobsCount"));
    }

    @Test
    void apiEnabledOnlyOmitsDisabledTriggerSourcesFromAgentRows(JenkinsRule j) throws Exception {
        j.createSlave("agent", "linux", null);
        FreeStyleProject target = j.createFreeStyleProject("target");
        FreeStyleProject disabledTrigger = j.createFreeStyleProject("disabled-trigger");
        disabledTrigger
                .getBuildersList()
                .add(new TriggerBuilder(new BlockableBuildTriggerConfig(
                        target.getName(), null, List.of(new NodeLabelBuildParameter("NODE", "agent")))));
        disabledTrigger.disable();

        assertEquals(1, findApiNode(j, "labelsdashboard/api/json", "agent").getInt("triggeredJobsCount"));
        assertEquals(
                0,
                findApiNode(j, "labelsdashboard/api/json?enabledOnly=true", "agent")
                        .getInt("triggeredJobsCount"));
    }

    private static net.sf.json.JSONObject findApiNode(JenkinsRule j, String path, String name) throws Exception {
        var nodes = j.getJSON(path).getJSONObject().getJSONArray("nodes");
        for (int i = 0; i < nodes.size(); i++) {
            var node = nodes.getJSONObject(i);
            if (name.equals(node.getString("name"))) {
                return node;
            }
        }
        throw new AssertionError("Node missing from API response: " + name);
    }

    private static net.sf.json.JSONObject findApiLabel(JenkinsRule j, String path, String name) throws Exception {
        var labels = j.getJSON(path).getJSONObject().getJSONArray("labels");
        for (int i = 0; i < labels.size(); i++) {
            var label = labels.getJSONObject(i);
            if (name.equals(label.getString("label"))) {
                return label;
            }
        }
        throw new AssertionError("Label missing from API response: " + name);
    }
}
