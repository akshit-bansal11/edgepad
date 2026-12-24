import credits from "./credits";
import decisions from "./decisions";
import history from "./history";
import install from "./install";
import limits from "./limits";
import overview from "./overview";
import settings from "./settings";
import shell from "./shell";
import troubleshooting from "./troubleshooting";
import using from "./using";

export const docs = {
  ...shell,
  ...overview,
  ...install,
  ...using,
  ...settings,
  ...troubleshooting,
  ...decisions,
  ...limits,
  ...history,
  ...credits,
};
