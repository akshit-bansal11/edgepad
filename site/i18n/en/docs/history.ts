/** The version history section on /docs. */
const history = {
  "docs.history.eyebrow": "Reference",
  "docs.history.title": "Version history",
  "docs.history.lede":
    "The full record is {changelog}, which follows Keep a Changelog. Versions follow Semantic Versioning.",
  "docs.history.noteLabel": "Both halves, same release",
  "docs.history.note":
    "The two apps refuse each other at the handshake when their protocol versions differ, and say so. 1.0.0 through 2.3.0 all speak version 3, so any two of them interoperate, and only the matching pair knows about the newer controls. 3.0.0 through 3.5.0 speak version 4, 4.0.0 through 4.2.1 speak version 5, every 5.x release speaks version 6 and 6.0.0 speaks version 7; each refuses the others outright, which is what a new frame type costs.",
};

export default history;
