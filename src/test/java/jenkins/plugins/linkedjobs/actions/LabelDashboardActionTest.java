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
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import hudson.model.FreeStyleProject;
import hudson.model.Label;
import hudson.model.ParametersDefinitionProperty;
import hudson.plugins.parameterizedtrigger.BlockableBuildTriggerConfig;
import hudson.plugins.parameterizedtrigger.TriggerBuilder;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.jvnet.hudson.test.JenkinsRule;
import org.jvnet.hudson.test.MockFolder;
import org.jvnet.hudson.test.junit.jupiter.WithJenkins;
import org.jvnet.jenkins.plugins.nodelabelparameter.LabelParameterDefinition;
import org.jvnet.jenkins.plugins.nodelabelparameter.parameterizedtrigger.NodeLabelBuildParameter;

@WithJenkins
class LabelDashboardActionTest {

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
}
