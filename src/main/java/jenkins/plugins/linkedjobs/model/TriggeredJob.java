package jenkins.plugins.linkedjobs.model;

import hudson.model.AbstractProject;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

// POJO to represent a triggered job and the list
// of the job(s) triggering it
public class TriggeredJob {

    private AbstractProject<?, ?> triggeredJob;
    private ArrayList<AbstractProject<?, ?>> triggeringJobs;

    public TriggeredJob(AbstractProject<?, ?> triggeredJob, AbstractProject<?, ?> triggeringJob) {
        this.triggeredJob = triggeredJob;
        triggeringJobs = new ArrayList<AbstractProject<?, ?>>();
        triggeringJobs.add(triggeringJob);
    }

    public void addTriggeringJob(AbstractProject<?, ?> triggeringJob) {
        if (!triggeringJobs.contains(triggeringJob)) {
            triggeringJobs.add(triggeringJob);
        }
    }

    void removeDisabledTriggeringJobs() {
        triggeringJobs.removeIf(AbstractProject::isDisabled);
    }

    boolean hasTriggeringJobs() {
        return !triggeringJobs.isEmpty();
    }

    public AbstractProject<?, ?> getTriggeredJob() {
        return triggeredJob;
    }

    public List<AbstractProject<?, ?>> getTriggeringJobs() {
        triggeringJobs.sort(Comparator.comparing(AbstractProject::getFullDisplayName));
        return triggeringJobs;
    }
}
