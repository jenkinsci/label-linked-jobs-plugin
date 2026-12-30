package jenkins.plugins.linkedjobs.helpers;

import hudson.matrix.MatrixConfiguration;
import hudson.matrix.MatrixProject;
import hudson.model.AbstractProject;
import hudson.model.JobProperty;
import hudson.model.Label;
import hudson.model.ParameterDefinition;
import hudson.model.ParametersDefinitionProperty;
import hudson.model.Project;
import hudson.plugins.parameterizedtrigger.AbstractBuildParameterFactory;
import hudson.plugins.parameterizedtrigger.AbstractBuildParameters;
import hudson.plugins.parameterizedtrigger.BuildTrigger;
import hudson.plugins.parameterizedtrigger.BuildTriggerConfig;
import hudson.plugins.parameterizedtrigger.PredefinedBuildParameters;
import hudson.plugins.parameterizedtrigger.TriggerBuilder;
import hudson.tasks.Builder;
import hudson.tasks.Publisher;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import jenkins.model.Jenkins;
import jenkins.plugins.linkedjobs.model.TriggeredJob;
import org.jvnet.jenkins.plugins.nodelabelparameter.Constants;
import org.jvnet.jenkins.plugins.nodelabelparameter.LabelParameterDefinition;
import org.jvnet.jenkins.plugins.nodelabelparameter.NodeParameterDefinition;
import org.jvnet.jenkins.plugins.nodelabelparameter.parameterizedtrigger.AllNodesForLabelBuildParameterFactory;
import org.jvnet.jenkins.plugins.nodelabelparameter.parameterizedtrigger.NodeLabelBuildParameter;

public class TriggeredJobsHelper {
    private static final Logger LOGGER = Logger.getLogger(TriggeredJobsHelper.class.getName());

    private static boolean nodeLabelPluginAvailable() {
        return Jenkins.get().getPlugin("nodelabelparameter") != null;
    }

    private static boolean pluginsAvailable() {
        return Jenkins.get().getPlugin("parameterized-trigger") != null && nodeLabelPluginAvailable();
    }

    // list all jobs with a Label or Node parameter from the NodeLabelParameter
    // plugin, grouped by the default label or default agents of that parameter
    public static void populateJobsWithLabelDefaultValue(
            HashMap<Label, List<AbstractProject<?, ?>>> jobsByDefaultLabel) {
        if (!nodeLabelPluginAvailable()) {
            return;
        }
        populateJobsWithLabelDefaultValue(jobsByDefaultLabel, Jenkins.get().getAllItems(AbstractProject.class));
    }

    public static void populateJobsWithLabelDefaultValue(
            HashMap<Label, List<AbstractProject<?, ?>>> jobsByDefaultLabel, List<AbstractProject> projects) {

        if (!nodeLabelPluginAvailable()) {
            return;
        }

        // scan through all jobs defined on this jenkins instance
        for (AbstractProject<?, ?> job : projects) {
            // scan through the properties of each job
            for (JobProperty<?> property : job.getProperties().values()) {
                if (!(property instanceof ParametersDefinitionProperty)) {
                    continue;
                }

                // this job is 'parameterized', loop through its parameters list
                for (ParameterDefinition pdef : ((ParametersDefinitionProperty) property).getParameterDefinitions()) {
                    if (pdef instanceof NodeParameterDefinition) {
                        List<String> agents = ((NodeParameterDefinition) pdef).getDefaultSlaves();
                        if (agents != null) {
                            for (String agent : agents) {
                                if (agent == null || agent.isBlank() || Constants.ALL_NODES.equals(agent)) {
                                    continue;
                                }
                                Label label = Jenkins.get().getLabelAtom(agent);
                                List<AbstractProject<?, ?>> jobs =
                                        jobsByDefaultLabel.computeIfAbsent(label, key -> new ArrayList<>());
                                if (!jobs.contains(job)) {
                                    jobs.add(job);
                                }
                            }
                        }
                        continue;
                    }
                    if (!(pdef instanceof LabelParameterDefinition)) {
                        continue;
                    }
                    String defaultLabel = ((LabelParameterDefinition) pdef).defaultValue;
                    if (isSupportedLabel(defaultLabel)) {
                        Label label = Jenkins.get().getLabel(defaultLabel);
                        List<AbstractProject<?, ?>> jobsForThisLabel = jobsByDefaultLabel.get(label);
                        if (jobsForThisLabel == null) {
                            jobsForThisLabel = new ArrayList<AbstractProject<?, ?>>();
                            jobsByDefaultLabel.put(label, jobsForThisLabel);
                        }
                        if (!jobsForThisLabel.contains(job)) {
                            jobsForThisLabel.add(job);
                        }
                    }
                }
            }
        }
    }

    // list all jobs that are triggered by other jobs, for which configuration makes
    // use of
    // NodeLabel Parameter Plugin and Parameterized Trigger Plugin to override 'on
    // the fly'
    // the label parameter of the triggered job
    public static void populateTriggeredJobs(
            HashMap<Label, HashMap<AbstractProject<?, ?>, TriggeredJob>> triggeredJobsByLabel) {
        if (!pluginsAvailable()) {
            return;
        }
        populateTriggeredJobs(triggeredJobsByLabel, Jenkins.get().getAllItems(AbstractProject.class));
    }

    public static void populateTriggeredJobs(
            HashMap<Label, HashMap<AbstractProject<?, ?>, TriggeredJob>> triggeredJobsByLabel,
            List<AbstractProject> projects) {

        if (!pluginsAvailable()) {
            return;
        }

        for (AbstractProject<?, ?> triggeringJob : projects) {
            // this job is triggering other jobs...
            for (BuildTriggerConfig config : getTriggerConfigs(triggeringJob)) {
                List<AbstractProject> triggeredJobs = config.getProjectList(triggeringJob.getParent(), null);

                // use case one: a Parameters section
                for (AbstractBuildParameters parameter : config.getConfigs()) {
                    if (parameter instanceof NodeLabelBuildParameter) {
                        // job is triggering other jobs based on specific label
                        // using the nodelabelparameter plugin
                        addTriggeredJobsByLabel(
                                triggeredJobsByLabel,
                                ((NodeLabelBuildParameter) parameter).nodeLabel,
                                triggeredJobs,
                                triggeringJob);
                    } else if (parameter instanceof PredefinedBuildParameters predefined) {
                        // Predefined parameters can supply labels to downstream jobs.
                        String properties = predefined.getProperties();
                        if (properties == null || properties.isBlank()) {
                            continue;
                        }
                        Properties p = new Properties();
                        try (StringReader reader = new StringReader(properties)) {
                            p.load(reader);
                        } catch (IOException | IllegalArgumentException e) {
                            LOGGER.log(
                                    Level.WARNING,
                                    "Skipping malformed predefined parameters in job {0}",
                                    triggeringJob.getFullName());
                            continue;
                        }

                        // remove all potentially unacceptable label (because of macro/token usage)
                        Set<Object> keysSet = p.keySet();
                        for (Iterator<Object> ite = keysSet.iterator(); ite.hasNext(); ) {
                            String key = (String) ite.next();
                            if (!isSupportedLabel(p.getProperty(key))) {
                                ite.remove();
                            }
                        }
                        addTriggeredJobsByPredefinedParameters(triggeredJobsByLabel, p, triggeredJobs, triggeringJob);
                    }
                }

                // use case two: a ParameterFactories section
                List<AbstractBuildParameterFactory> factories = config.getConfigFactories();
                if (factories == null) {
                    continue;
                }

                for (AbstractBuildParameterFactory factory : factories) {
                    if (!(factory instanceof AllNodesForLabelBuildParameterFactory)) {
                        continue;
                    }

                    // job is triggering other jobs based on specific label
                    // using the nodelabelparameter plugin
                    addTriggeredJobsByLabel(
                            triggeredJobsByLabel,
                            ((AllNodesForLabelBuildParameterFactory) factory).nodeLabel,
                            triggeredJobs,
                            triggeringJob);
                }
            }
        }
    }

    // list the trigger configurations of a job, from its build steps and its post-build actions
    private static List<BuildTriggerConfig> getTriggerConfigs(AbstractProject<?, ?> job) {
        List<Builder> builders = List.of();
        if (Jenkins.get().getPlugin("matrix-project") != null && MatrixJobs.isMatrixJob(job)) {
            if (MatrixJobs.isConfiguration(job)) {
                // it shares the steps of its matrix job, which is scanned on its own
                return List.of();
            }
            builders = MatrixJobs.getBuilders(job);
        } else if (job instanceof Project<?, ?> project) {
            builders = project.getBuilders();
        }

        List<BuildTriggerConfig> configs = new ArrayList<>();
        for (Builder builder : builders) {
            if (builder instanceof TriggerBuilder triggerBuilder) {
                configs.addAll(triggerBuilder.getConfigs());
            }
        }
        for (Publisher publisher : job.getPublishersList()) {
            if (publisher instanceof BuildTrigger buildTrigger) {
                configs.addAll(buildTrigger.getConfigs());
            }
        }
        return configs;
    }

    // Matrix Project is an optional dependency: keep its classes out of the helper itself,
    // so that they are only loaded when the plugin is active
    private static class MatrixJobs {
        static boolean isMatrixJob(AbstractProject<?, ?> job) {
            return job instanceof MatrixProject || isConfiguration(job);
        }

        static boolean isConfiguration(AbstractProject<?, ?> job) {
            return job instanceof MatrixConfiguration;
        }

        static List<Builder> getBuilders(AbstractProject<?, ?> job) {
            return ((MatrixProject) job).getBuilders();
        }
    }

    private static void addTriggeredJobsByPredefinedParameters(
            HashMap<Label, HashMap<AbstractProject<?, ?>, TriggeredJob>> triggeredJobsByLabel,
            Properties p,
            List<AbstractProject> triggeredJobs,
            AbstractProject<?, ?> triggeringJob) {

        if (triggeredJobs == null) {
            return;
        }

        // loop through the list of jobs triggered by the triggeringJob
        for (AbstractProject<?, ?> triggeredJob : triggeredJobs) {

            // find the parameterized settings of the triggered job
            for (JobProperty<?> property : triggeredJob.getProperties().values()) {
                if (!(property instanceof ParametersDefinitionProperty)) {
                    continue;
                }
                ParametersDefinitionProperty pdproperties = (ParametersDefinitionProperty) property;

                // loop through the list of predefined properties of the triggeringJob
                for (Map.Entry<Object, Object> entry : p.entrySet()) {
                    String strParameterName = entry.getKey().toString();
                    String strParameterValue = entry.getValue().toString();
                    // is there a matching parameter in the triggered job?
                    ParameterDefinition pdef = pdproperties.getParameterDefinition(strParameterName);
                    if (pdef instanceof LabelParameterDefinition || pdef instanceof NodeParameterDefinition) {
                        // Node parameters name an agent literally, even when its name contains spaces.
                        Label label = pdef instanceof NodeParameterDefinition
                                ? Jenkins.get().getLabelAtom(strParameterValue)
                                : Jenkins.get().getLabel(strParameterValue);
                        // let's store it in our result
                        HashMap<AbstractProject<?, ?>, TriggeredJob> jobsTriggeredByCurrentLabel =
                                triggeredJobsByLabel.get(label);
                        if (jobsTriggeredByCurrentLabel == null) {
                            // create data structure for this label in the result if it doesn't exist yet
                            jobsTriggeredByCurrentLabel = new HashMap<AbstractProject<?, ?>, TriggeredJob>();
                            triggeredJobsByLabel.put(label, jobsTriggeredByCurrentLabel);
                        }
                        // associate triggered job to triggering job
                        TriggeredJob triggeredJobData = jobsTriggeredByCurrentLabel.get(triggeredJob);
                        if (triggeredJobData == null) {
                            triggeredJobData = new TriggeredJob(triggeredJob, triggeringJob);
                            jobsTriggeredByCurrentLabel.put(triggeredJob, triggeredJobData);
                        } else {
                            triggeredJobData.addTriggeringJob(triggeringJob);
                        }
                    }
                }
            }
        }
    }

    static boolean isSupportedLabel(String strLabel) {
        if (strLabel == null || strLabel.isBlank()) {
            return false;
        }
        // if label contains a macro, ignore it altogether. It could be complicated, or
        // even impossible
        // to expand the macro without being in the context of a build
        // see JENKINS-27588

        // first look for the ${...} syntax
        int start = strLabel.indexOf("${");
        int end = start < 0 ? -1 : strLabel.indexOf("}", start + 2);
        if (0 <= start && start <= end) {
            return false;
        }

        // then test also the $TOKEN syntax, at every position in the label
        for (int index = strLabel.indexOf('$'); index >= 0; index = strLabel.indexOf('$', index + 1)) {
            if (index + 1 < strLabel.length()) {
                Character nextChar = strLabel.charAt(index + 1);
                if (('a' <= nextChar && nextChar <= 'z') || ('A' <= nextChar && nextChar <= 'Z') || nextChar == '_') {
                    return false;
                }
            }
        }
        return true;
    }

    private static void addTriggeredJobsByLabel(
            HashMap<Label, HashMap<AbstractProject<?, ?>, TriggeredJob>> triggeredJobsByLabel,
            String strLabel,
            List<AbstractProject> triggeredJobs,
            AbstractProject<?, ?> triggeringJob) {

        if (triggeredJobs.isEmpty() || !isSupportedLabel(strLabel)) {
            return;
        }

        Label label = Jenkins.get().getLabel(strLabel);

        HashMap<AbstractProject<?, ?>, TriggeredJob> jobsTriggeredByCurrentLabel = triggeredJobsByLabel.get(label);
        if (jobsTriggeredByCurrentLabel == null) {
            // create data structure for this label in the result if it doesn't exist yet
            jobsTriggeredByCurrentLabel = new HashMap<AbstractProject<?, ?>, TriggeredJob>();
            triggeredJobsByLabel.put(label, jobsTriggeredByCurrentLabel);
        }

        // scan the list of all triggered jobs
        for (AbstractProject<?, ?> triggeredJob : triggeredJobs) {
            // and store them, associated to the triggering job and currentLabel
            TriggeredJob triggeredJobData = jobsTriggeredByCurrentLabel.get(triggeredJob);
            if (triggeredJobData == null) {
                triggeredJobData = new TriggeredJob(triggeredJob, triggeringJob);
                jobsTriggeredByCurrentLabel.put(triggeredJob, triggeredJobData);
            } else {
                triggeredJobData.addTriggeringJob(triggeringJob);
            }
        }
    }
}
