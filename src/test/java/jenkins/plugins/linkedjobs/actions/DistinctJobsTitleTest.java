package jenkins.plugins.linkedjobs.actions;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import jenkins.plugins.linkedjobs.model.JobsGroup;
import jenkins.plugins.linkedjobs.model.TriggeredJob;
import org.junit.jupiter.api.Test;
import org.jvnet.hudson.test.JenkinsRule;
import org.jvnet.hudson.test.junit.jupiter.WithJenkins;

@WithJenkins
class DistinctJobsTitleTest {
    @Test
    void countsTheSameJobOnlyOnceAcrossCategories(JenkinsRule j) throws Exception {
        var job = j.createFreeStyleProject("job");
        var trigger = j.createFreeStyleProject("trigger");
        var group = new JobsGroup(j.jenkins.getLabel("linux"));
        group.addJob(job);
        group.addJobsWithDefaultValue(List.of(job));
        group.addTriggeredJobs(List.of(new TriggeredJob(job, trigger)));
        assertFalse(group.getHasMoreThanOneJob());

        group.addJob(trigger);
        assertTrue(group.getHasMoreThanOneJob());
    }
}
