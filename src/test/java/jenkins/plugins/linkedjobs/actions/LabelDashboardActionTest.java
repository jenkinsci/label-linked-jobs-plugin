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

import hudson.ExtensionList;
import hudson.model.AbstractProject;
import hudson.model.FreeStyleProject;
import hudson.plugins.parameterizedtrigger.BlockableBuildTriggerConfig;
import hudson.plugins.parameterizedtrigger.TriggerBuilder;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import net.sf.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.jvnet.hudson.test.JenkinsRule;
import org.jvnet.hudson.test.MockFolder;
import org.jvnet.hudson.test.junit.jupiter.WithJenkins;
import org.jvnet.jenkins.plugins.nodelabelparameter.parameterizedtrigger.NodeLabelBuildParameter;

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
}
