/*
 * The MIT License
 *
 * Copyright (C) 2014, 2015 Dominique Brice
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

package jenkins.plugins.linkedjobs.model;

import hudson.model.AbstractProject;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.kohsuke.stapler.export.Exported;
import org.kohsuke.stapler.export.ExportedBean;

@ExportedBean(defaultVisibility = 2)
public abstract class AbstractJobsGroup {

    // list of jobs functionally tied to this label/node
    protected ArrayList<AbstractProject<?, ?>> jobs;
    // list of jobs using this label/node and triggered by another job - JENKINS-27588
    protected ArrayList<TriggeredJob> triggeredJobs;
    private final Map<AbstractProject<?, ?>, TriggeredJob> triggeredByTarget = new HashMap<>();
    private final Set<AbstractProject<?, ?>> defaultValueJobs = new HashSet<>();
    // list of jobs using this label/node for the default value of their Label parameter - JENKINS-27588
    protected ArrayList<AbstractProject<?, ?>> jobsWithLabelDefaultValue;

    protected AbstractJobsGroup() {
        jobs = new ArrayList<AbstractProject<?, ?>>();
        triggeredJobs = new ArrayList<TriggeredJob>();
        jobsWithLabelDefaultValue = new ArrayList<AbstractProject<?, ?>>();
    }

    public void addJob(AbstractProject<?, ?> job) {
        jobs.add(job);
    }

    public void addTriggeredJobs(Collection<TriggeredJob> jobs) {
        for (TriggeredJob job : jobs) {
            TriggeredJob existing = triggeredByTarget.get(job.getTriggeredJob());
            for (AbstractProject<?, ?> trigger : job.getTriggeringJobs()) {
                if (existing == null) {
                    existing = new TriggeredJob(job.getTriggeredJob(), trigger);
                    triggeredJobs.add(existing);
                    triggeredByTarget.put(job.getTriggeredJob(), existing);
                } else {
                    existing.addTriggeringJob(trigger);
                }
            }
        }
    }

    public void addJobsWithDefaultValue(Collection<AbstractProject<?, ?>> jobs) {
        for (AbstractProject<?, ?> job : jobs) {
            if (defaultValueJobs.add(job)) {
                jobsWithLabelDefaultValue.add(job);
            }
        }
    }

    private static final Comparator<AbstractProject<?, ?>> JOB_NAME_COMPARATOR =
            Comparator.comparing(AbstractProject::getFullDisplayName);

    // ************************************************
    // functions used to render display in index.jelly
    // ************************************************

    @Exported
    public int getJobsCount() {
        return jobs.size();
    }

    @Exported
    public int getTriggeredJobsCount() {
        return triggeredJobs.size();
    }

    // return the number of jobs that uses this labelAtom or node's labelAtom
    // as (part of) their default value for a Label parameter

    @Exported
    public int getJobsWithLabelDefaultValueCount() {
        return jobsWithLabelDefaultValue.size();
    }

    @Exported
    public List<AbstractProject<?, ?>> getJobs() {
        jobs.sort(JOB_NAME_COMPARATOR);
        return jobs;
    }

    @Exported
    public List<TriggeredJob> getTriggeredJobs() {
        triggeredJobs.sort(Comparator.comparing(
                triggeredJob -> triggeredJob.getTriggeredJob().getFullDisplayName()));
        return triggeredJobs;
    }

    @Exported
    public List<AbstractProject<?, ?>> getJobsWithLabelDefaultValue() {
        jobsWithLabelDefaultValue.sort(JOB_NAME_COMPARATOR);
        return jobsWithLabelDefaultValue;
    }

    /** Remove disabled targets from each kind of job shown in this group. */
    public void removeDisabledJobs() {
        jobs.removeIf(AbstractProject::isDisabled);
        triggeredJobs.removeIf(job -> job.getTriggeredJob().isDisabled());
        jobsWithLabelDefaultValue.removeIf(AbstractProject::isDisabled);
    }

    /** Remove disabled trigger sources and targets without any enabled sources. */
    public void removeDisabledTriggerSources() {
        triggeredJobs.forEach(TriggeredJob::removeDisabledTriggeringJobs);
        triggeredJobs.removeIf(job -> !job.hasTriggeringJobs());
    }

    public boolean isEmpty() {
        return jobs.isEmpty() && triggeredJobs.isEmpty() && jobsWithLabelDefaultValue.isEmpty();
    }

    @Exported
    public boolean getHasMoreThanOneJob() {
        Set<AbstractProject<?, ?>> distinctJobs = new HashSet<>(jobs);
        distinctJobs.addAll(jobsWithLabelDefaultValue);
        for (TriggeredJob triggeredJob : triggeredJobs) {
            distinctJobs.add(triggeredJob.getTriggeredJob());
        }
        return distinctJobs.size() > 1;
    }
}
