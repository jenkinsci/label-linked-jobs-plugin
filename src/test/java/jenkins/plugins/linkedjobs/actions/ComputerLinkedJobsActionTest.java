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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import hudson.model.FreeStyleProject;
import hudson.model.Label;
import hudson.model.Node;
import hudson.slaves.DumbSlave;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.jvnet.hudson.test.JenkinsRule;
import org.jvnet.hudson.test.junit.jupiter.WithJenkins;

@WithJenkins
public class ComputerLinkedJobsActionTest {

    @Test
    void labelLessJobsAreShownOnlyForEligibleAgents(JenkinsRule j) throws Exception {
        j.jenkins.setNumExecutors(0);
        DumbSlave normal = j.createSlave("normal", "linux", null);
        normal.setMode(Node.Mode.NORMAL);
        DumbSlave exclusive = j.createSlave("exclusive", "linux", null);
        exclusive.setMode(Node.Mode.EXCLUSIVE);
        DumbSlave noExecutors = j.createSlave("no-executors", "linux", null);
        noExecutors.setNumExecutors(0);
        FreeStyleProject unlabeled = j.createFreeStyleProject("unlabeled");
        FreeStyleProject labeled = j.createFreeStyleProject("labeled");
        labeled.setAssignedLabel(Label.get("linux"));

        assertEquals(List.of(unlabeled), new ComputerLinkedJobsAction(normal.toComputer()).getLabelLessJobs());
        assertTrue(new ComputerLinkedJobsAction(exclusive.toComputer())
                .getLabelLessJobs()
                .isEmpty());
        assertTrue(new ComputerLinkedJobsAction(noExecutors.toComputer())
                .getLabelLessJobs()
                .isEmpty());

        try (var client = j.createWebClient()) {
            client.getOptions().setJavaScriptEnabled(false);
            var page = client.getPage(normal, "linkedjobs");
            assertTrue(page.asNormalizedText().contains("Jobs without an assigned label"));
            assertTrue(page.asNormalizedText().contains("unlabeled"));
            assertTrue(client.getPage(exclusive, "linkedjobs").getFirstByXPath("//*[@id='llj-computer-labelless-jobs']")
                    == null);
        }

        var action = new ComputerLinkedJobsAction(normal.toComputer());
        j.jenkins.removeNode(normal);
        assertTrue(action.getLabelLessJobs().isEmpty());
    }

    @Test
    void agentLinkedJobsPageHasAnAgentSpecificTitle(JenkinsRule j) throws Exception {
        DumbSlave agent = j.createSlave("agent", "linux", null);
        try (var client = j.createWebClient()) {
            var page = client.getPage(agent, "linkedjobs");
            assertTrue(page.getTitleText().contains("agent Linked Jobs"));
        }
    }

    @Test
    void linkedJobsIsEmptyOnceTheAgentIsDeleted(JenkinsRule j) throws Exception {
        DumbSlave agent = j.createSlave("agent", "linux", null);
        FreeStyleProject job = j.createFreeStyleProject();
        job.setAssignedLabel(Label.get("linux"));
        ComputerLinkedJobsAction action = new ComputerLinkedJobsAction(agent.toComputer());
        assertEquals(1, action.getLinkedJobs().size(), "the job should be linked while the agent exists");

        j.jenkins.removeNode(agent);

        assertNull(action.getNode(), "the computer should have lost its node");
        assertTrue(action.getLinkedJobs().isEmpty(), "a deleted agent should have no linked jobs");
    }
}
