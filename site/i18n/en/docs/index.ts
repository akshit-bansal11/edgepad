import credits from "./credits";
import decisions from "./decisions";
import history from "./history";
import limits from "./limits";
import settings from "./settings";
import shell from "./shell";
import troubleshooting from "./troubleshooting";
import using from "./using";

export const docs = {
  ...shell,
  ...using,
  ...settings,
  ...troubleshooting,
  ...decisions,
  ...limits,
  ...history,
  ...credits,
};
