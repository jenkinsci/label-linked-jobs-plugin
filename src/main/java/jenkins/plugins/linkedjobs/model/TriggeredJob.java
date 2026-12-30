package jenkins.plugins.linkedjobs.model;

import hudson.model.AbstractProject;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.kohsuke.stapler.export.Exported;
import org.kohsuke.stapler.export.ExportedBean;

// POJO to represent a triggered job and the list
// of the job(s) triggering it
// nested one level deeper than AbstractJobsGroup, so it needs a higher visibility to be exported by default
@ExportedBean(defaultVisibility = 3)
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

    @Exported
    public AbstractProject<?, ?> getTriggeredJob() {
        return triggeredJob;
    }

    @Exported
    public List<AbstractProject<?, ?>> getTriggeringJobs() {
        triggeringJobs.sort(Comparator.comparing(AbstractProject::getFullDisplayName));
        return triggeringJobs;
    }
}
