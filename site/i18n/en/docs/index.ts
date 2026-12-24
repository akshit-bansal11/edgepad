import credits from "./credits";
import decisions from "./decisions";
import history from "./history";
import limits from "./limits";
import shell from "./shell";

export const docs = {
  ...shell,
  ...decisions,
  ...limits,
  ...history,
  ...credits,
};
