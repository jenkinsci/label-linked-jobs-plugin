package jenkins.plugins.linkedjobs.helpers;

import static org.junit.jupiter.api.Assertions.assertEquals;

import hudson.model.Label;
import hudson.model.Node;
import org.junit.jupiter.api.Test;
import org.jvnet.hudson.test.JenkinsRule;
import org.jvnet.hudson.test.junit.jupiter.WithJenkins;

@WithJenkins
class NodesHelperTest {

    @Test
    void countsEligibleNodesForJobsWithAndWithoutLabels(JenkinsRule j) throws Exception {
        j.jenkins.setNumExecutors(0);
        var normal = j.createSlave("normal", "linux", null);
        var exclusive = j.createSlave("exclusive", "linux", null);
        exclusive.setMode(Node.Mode.EXCLUSIVE);
        var job = j.createFreeStyleProject();

        assertEquals(1, NodesHelper.getMatchingNodeCount(job));

        job.setAssignedLabel(Label.get("linux"));
        assertEquals(2, NodesHelper.getMatchingNodeCount(job));

        normal.setNumExecutors(0);
        assertEquals(1, NodesHelper.getMatchingNodeCount(job));
        job.setAssignedLabel(null);
        assertEquals(0, NodesHelper.getMatchingNodeCount(job));
    }
}
