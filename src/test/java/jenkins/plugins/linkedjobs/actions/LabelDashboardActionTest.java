package jenkins.plugins.linkedjobs.actions;

import static org.junit.jupiter.api.Assertions.assertEquals;

import hudson.model.FreeStyleProject;
import hudson.plugins.parameterizedtrigger.BlockableBuildTriggerConfig;
import hudson.plugins.parameterizedtrigger.TriggerBuilder;
import java.util.List;
import net.sf.json.JSONArray;
import net.sf.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.jvnet.hudson.test.JenkinsRule;
import org.jvnet.hudson.test.junit.jupiter.WithJenkins;
import org.jvnet.jenkins.plugins.nodelabelparameter.parameterizedtrigger.NodeLabelBuildParameter;

@WithJenkins
class LabelDashboardActionTest {

    @Test
    void apiListsTriggeredJobAndItsTriggeringJobs(JenkinsRule j) throws Exception {
        FreeStyleProject target = j.createFreeStyleProject("target");
        FreeStyleProject trigger = j.createFreeStyleProject("trigger");
        trigger.getBuildersList()
                .add(new TriggerBuilder(new BlockableBuildTriggerConfig(
                        target.getFullName(), null, List.of(new NodeLabelBuildParameter("LABEL", "foo")))));

        JSONObject label = findLabel(j.getJSON("labelsdashboard/api/json").getJSONObject(), "foo");

        assertEquals(1, label.getInt("triggeredJobsCount"));
        JSONObject triggered = label.getJSONArray("triggeredJobs").getJSONObject(0);
        assertEquals("target", triggered.getJSONObject("triggeredJob").getString("name"));
        JSONArray triggeringJobs = triggered.getJSONArray("triggeringJobs");
        assertEquals(1, triggeringJobs.size());
        assertEquals("trigger", triggeringJobs.getJSONObject(0).getString("name"));
    }

    private static JSONObject findLabel(JSONObject data, String name) {
        for (Object label : data.getJSONArray("labels")) {
            if (name.equals(((JSONObject) label).getString("label"))) {
                return (JSONObject) label;
            }
        }
        throw new AssertionError("Label " + name + " not found in " + data);
    }
}
