# Label Linked Jobs Plugin

[![Build Status](https://ci.jenkins.io/job/Plugins/job/label-linked-jobs-plugin/job/master/badge/icon)](https://ci.jenkins.io/job/Plugins/job/label-linked-jobs-plugin/job/master/)
[![Jenkins Plugin](https://img.shields.io/jenkins/plugin/v/label-linked-jobs.svg)](https://plugins.jenkins.io/label-linked-jobs/)
[![GitHub release](https://img.shields.io/github/release/jenkinsci/label-linked-jobs-plugin.svg?label=changelog)](https://github.com/jenkinsci/label-linked-jobs-plugin/releases/latest)
[![Jenkins Plugin Installs](https://img.shields.io/jenkins/plugin/i/label-linked-jobs.svg?color=blue)](https://plugins.jenkins.io/label-linked-jobs/)

<a href="https://jenkins.io">
    <img width="400" src="https://www.jenkins.io/images/jenkins-logo-title-dark.svg" alt="Jenkins logo">
</a>

## What it is

Label Linked Jobs shows how your jobs, labels and agents are tied together, and points out label
configurations that will cause trouble:

- A **Labels Dashboard** with every label and agent, and how many jobs use each one.
- **Orphaned jobs**: jobs whose label matches no agent or cloud, so they can never run.
- **Single-agent jobs**: jobs that can run on only one agent, so they stop when that agent goes down.
- **Label-less jobs**: jobs with no label at all.
- A **Linked Jobs** page on each label and each agent that lists the jobs tied to it.

It also counts jobs that use a label through the
[Parameterized Trigger](https://plugins.jenkins.io/parameterized-trigger/) and
[NodeLabel Parameter](https://plugins.jenkins.io/nodelabelparameter/) plugins, when those plugins are installed.

## Table of Contents

- [Installation](#installation)
- [Usage](#usage)
  - [Labels Dashboard](#labels-dashboard)
  - [Linked Jobs for a label](#linked-jobs-for-a-label)
  - [Linked Jobs for an agent](#linked-jobs-for-an-agent)
  - [Showing enabled jobs only](#showing-enabled-jobs-only)
- [Configuration](#configuration)
  - [Configuration as Code](#configuration-as-code)
- [API](#api)
  - [Endpoint](#endpoint)
  - [Example request](#example-request)
  - [Response](#response)
  - [Response fields](#response-fields)
- [Contributing](#contributing)
  - [Translations](#translations)
- [License](#license)

## Installation

Install **Label Linked Jobs** from **Manage Jenkins > Plugins > Available plugins**, or download the `.hpi`
from the [plugin site](https://plugins.jenkins.io/label-linked-jobs/) and upload it under
**Manage Jenkins > Plugins > Advanced settings > Deploy Plugin**.

The plugin needs Jenkins 2.580.1 or newer. Matrix Project, Parameterized Trigger and NodeLabel Parameter are optional:
the plugin uses them when they are installed.

## Usage

### Labels Dashboard

Open **Labels Dashboard** from the label icon in the Jenkins header, or go to `/labelsdashboard/`.

![Labels Dashboard](docs/images/labels-dashboard.png)

- **Labels** and **Agents** list how many jobs use each label and agent, including triggered jobs and jobs that use it
  as the default value of a Label parameter. A red icon marks a label that no agent or cloud provides, and a yellow
  icon marks a label that no job uses.
- **Orphaned Jobs** lists jobs that cannot run anywhere because of their label configuration.
- **Single-agent Jobs** lists, per agent, the jobs that can run only on that agent.
- **Label-less jobs** lists jobs with no label. This section can be turned off in the [settings](#configuration).

Click a label's job count to open its Linked Jobs page. If that page is not turned on for the label yet, the count
links to the label's Configure page instead (see below).

### Linked Jobs for a label

The Linked Jobs page of a label is turned on per label. Open the label (for example from the Labels Dashboard),
click **Configure**, check **Activate plugin to list projects linked to this label**, and save.

![Activate the plugin on a label](docs/images/label-configure.png)

A **Linked Jobs** link then appears in the label's side panel. It lists the jobs that use the label, grouped by their
label expression, with the agents that match each expression.

![Linked Jobs for a label](docs/images/label-linked-jobs.png)

### Linked Jobs for an agent

Every agent has a **Linked Jobs** link in its side panel, with no setup needed. It shows the agent's labels, the jobs
that can run on it, and the jobs that can run only on this agent.

![Linked Jobs for an agent](docs/images/agent-linked-jobs.png)

### Showing enabled jobs only

The Labels Dashboard and the Linked Jobs pages for labels and agents can hide disabled jobs. Use **Show enabled jobs only**
on the page to enable the filter, and **Show all jobs** to turn it off. The default view includes disabled jobs.
The filter applies to the current request; it does not change any job configuration.

You can also open the dashboard with `/labelsdashboard/?enabledOnly=true`. When the filter is on, following a
label's job count to its Linked Jobs page carries the filter along. Remove the query parameter or set it to
`false` to return to the unfiltered view.

## Configuration

The settings are on their own page: **Manage Jenkins > Label Linked Jobs**. Users with Overall/Manage can change
them; users with Overall/SystemRead see them read-only. The page also links to the Labels Dashboard.

![Label Linked Jobs settings](docs/images/settings.png)

| Setting | What it does |
| --- | --- |
| Linked Jobs - Detailed projects list | Uncheck to see a condensed list of the projects on the Linked Jobs pages |
| Labels Dashboard - Detailed projects list | Uncheck to see condensed lists of jobs on the Labels Dashboard |
| Labels Dashboard - Label-less jobs | Check to list the jobs with no labels on the Labels Dashboard |
| List single-node/exclusive jobs | Check to list the jobs that can run on only one node (Labels Dashboard, Linked Jobs for nodes) |

> **Deprecated location:** earlier versions showed these settings in a "Linked Jobs Plugin Configuration" section of
> **Manage Jenkins > System** (Configure System). That section is gone. Saved values carry over unchanged, as they are
> stored in the same file (`jenkins.plugins.linkedjobs.settings.GlobalSettings.xml`). If you manage Jenkins with
> Configuration as Code, check your YAML after upgrading: the settings are no longer in the `unclassified` category
> (see [Configuration as Code](#configuration-as-code)).

### Configuration as Code

With the [Configuration as Code](https://plugins.jenkins.io/configuration-as-code/) plugin, set the same values in
YAML. They sit under the `labellinkedjobs` category, which matches the Label Linked Jobs page:

```yaml
labellinkedjobs:
  labelLinkedJobs:
    detailedView: true
    dashboardOrphanedJobsDetailedView: true
    showSingleNodeJobs: true
    showLabellessJobs: false
```

| Key | Setting |
| --- | --- |
| `detailedView` | Linked Jobs - Detailed projects list |
| `dashboardOrphanedJobsDetailedView` | Labels Dashboard - Detailed projects list |
| `showLabellessJobs` | Labels Dashboard - Label-less jobs |
| `showSingleNodeJobs` | List single-node/exclusive jobs |

All four default to `true`. **Manage Jenkins > Configuration as Code > View Configuration** shows the current values.

## API

### Endpoint

The plugin exposes a REST endpoint that returns information about Jenkins labels, nodes and their related jobs.
The response format is selected by the URL suffix: `json` or `xml`.

```http
GET http://localhost:8080/labelsdashboard/api/json
```

To omit disabled jobs from the response, add `?enabledOnly=true` to the endpoint URL.

### Example request

Run this command against a Jenkins instance where the Label Linked Jobs plugin is installed:

```bash
curl -u USERNAME:API_TOKEN \
  "http://localhost:8080/labelsdashboard/api/json"
```

Replace `USERNAME` and `API_TOKEN` with your Jenkins username and API token. The Jenkins instance must be accessible at the specified URL.

### Response

The endpoint returns a JSON object with the `labels` and `nodes` arrays.

Example response:

```json
{
  "labels": [
    {
      "cloudsCount": 0,
      "description": "",
      "hasMoreThanOneJob": false,
      "jobs": [],
      "jobsCount": 0,
      "jobsWithLabelDefaultValue": [],
      "jobsWithLabelDefaultValueCount": 0,
      "label": "java",
      "labelURL": "label/java/",
      "nodesCount": 1,
      "pluginActiveForLabel": false,
      "triggeredJobs": [],
      "triggeredJobsCount": 0
    }
  ],
  "nodes": [
    {
      "hasMoreThanOneJob": false,
      "jobs": [],
      "jobsCount": 0,
      "jobsWithLabelDefaultValue": [],
      "jobsWithLabelDefaultValueCount": 0,
      "triggeredJobs": [],
      "triggeredJobsCount": 0,
      "labelURL": "label/built-in/",
      "name": "Jenkins",
      "nodeURL": "computer/(built-in)/"
    }
  ]
}
```

The values shown are illustrative. Actual values depend on the Jenkins configuration.

### Response fields

#### Shared fields

These fields appear in every object of both `labels` and `nodes`.

| Field | Type | Description |
|---|---|---|
| `jobs` | array | Jobs functionally tied to this label or node |
| `jobsCount` | number | Number of entries in `jobs` |
| `triggeredJobs` | array | Jobs that use this label or node and are triggered by another job |
| `triggeredJobsCount` | number | Number of entries in `triggeredJobs` |
| `jobsWithLabelDefaultValue` | array | Jobs that use this label or node in the default value of their Label parameter |
| `jobsWithLabelDefaultValueCount` | number | Number of entries in `jobsWithLabelDefaultValue` |
| `hasMoreThanOneJob` | boolean | `true` if `jobs`, `triggeredJobs` and `jobsWithLabelDefaultValue` together contain more than one job |

#### `labels` fields

| Field | Type | Description |
|---|---|---|
| `label` | string | Name of the label |
| `labelURL` | string | Relative URL of the label page |
| `description` | string | Description configured for the label, may be empty or `null` |
| `nodesCount` | number | Number of nodes that define this label |
| `cloudsCount` | number | Number of clouds that can provision this label |
| `pluginActiveForLabel` | boolean | `true` if the Label Linked Jobs action is attached to the label |

#### `nodes` fields

| Field | Type | Description |
|---|---|---|
| `name` | string | Display name of the node |
| `labelURL` | string | Relative URL of the node's own label page |
| `nodeURL` | string | Relative URL of the node page, or `null` if unavailable |

## Contributing

Contributions are welcome. See the Jenkins [contribution guidelines](https://github.com/jenkinsci/.github/blob/master/CONTRIBUTING.md),
and open an [issue](https://github.com/jenkinsci/label-linked-jobs-plugin/issues) to discuss larger changes first.

To build and try the plugin locally (JDK 21 or newer):

```bash
mvn clean verify     # build, run the tests and the static checks
mvn hpi:run          # start Jenkins with the plugin at http://localhost:8080/jenkins/
```

### Translations

[![Help translate](https://img.shields.io/badge/Crowdin-Help_translate-blue)](https://crowdin.jenkins.io/)

Once the plugin is registered with Crowdin, contributors can:

1. Visit [Jenkins Crowdin](https://crowdin.jenkins.io/).
2. Select the Label Linked Jobs project and a target language.
3. Submit or review translations.

Approved translations are synchronized through pull requests.

See the [Jenkins translation guide](https://www.jenkins.io/doc/developer/crowdin/translating-plugins/).

#### Maintainer setup

Before synchronization can run:

1. Register the plugin with Jenkins Crowdin through the
   [infrastructure helpdesk](https://github.com/jenkins-infra/helpdesk/issues).
2. Set the numeric project ID in the repository Actions variable
   `CROWDIN_PROJECT_ID`.
3. Configure the repository Actions secret `CROWDIN_PERSONAL_TOKEN`.
4. Ensure GitHub Actions can create translation pull requests.
5. Run the Crowdin workflow manually on the default branch.

See the [Crowdin integration guide](https://www.jenkins.io/doc/developer/crowdin/crowdin-integration/).

## License

Distributed under the MIT License. See [LICENSE.txt](LICENSE.txt) for more information.
