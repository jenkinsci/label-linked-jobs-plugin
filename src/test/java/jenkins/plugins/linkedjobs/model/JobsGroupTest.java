package jenkins.plugins.linkedjobs.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import hudson.model.Label;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.jvnet.hudson.test.JenkinsRule;
import org.jvnet.hudson.test.junit.jupiter.WithJenkins;

@WithJenkins
class JobsGroupTest {
    @Test
    void enabledOnlyRemovesDisabledTriggerSources(JenkinsRule j) throws Exception {
        var target = j.createFreeStyleProject("target");
        var disabled = j.createFreeStyleProject("disabled-source");
        disabled.disable();
        var enabled = j.createFreeStyleProject("enabled-source");
        var triggered = new TriggeredJob(target, disabled);
        triggered.addTriggeringJob(enabled);
        var group = new JobsGroup(Label.get("linux"));
        group.addTriggeredJobs(List.of(triggered));

        group.removeDisabledJobs();
        group.removeDisabledTriggerSources();

        assertEquals(1, group.getTriggeredJobsCount());
        assertEquals(List.of(enabled), group.getTriggeredJobs().getFirst().getTriggeringJobs());
        assertEquals(2, triggered.getTriggeringJobs().size());
    }

    @Test
    void enabledOnlyRemovesTargetsWithNoEnabledTriggers(JenkinsRule j) throws Exception {
        var target = j.createFreeStyleProject("target");
        var disabled = j.createFreeStyleProject("disabled-source");
        disabled.disable();
        var group = new JobsGroup(Label.get("linux"));
        group.addTriggeredJobs(List.of(new TriggeredJob(target, disabled)));

        group.removeDisabledJobs();
        group.removeDisabledTriggerSources();

        assertTrue(group.isEmpty());
    }
}
