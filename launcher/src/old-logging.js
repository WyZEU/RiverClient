// Log4Shell protection for old Minecraft. Versions before 1.18.1 ship a log4j that runs
// lookups found in log messages, so a chat line can run code. Mojang's launcher passes a
// logging config that blocks it, and any other launcher has to do the same.
//
// These are Mojang's filters with a plain-text console layout instead of XML, so the game
// log stays readable.
const fs = require("node:fs");
const path = require("node:path");

const config = (message, filter) => `<?xml version="1.0" encoding="UTF-8"?>
<Configuration status="WARN">
  <Appenders>
    <Console name="SysOut" target="SYSTEM_OUT">
      <PatternLayout pattern="[%d{HH:mm:ss}] [%t/%level]: ${message}%n" />
    </Console>
    <RollingRandomAccessFile name="File" fileName="logs/latest.log" filePattern="logs/%d{yyyy-MM-dd}-%i.log.gz">
      <PatternLayout pattern="[%d{HH:mm:ss}] [%t/%level]: ${message}%n" />
      <Policies>
        <TimeBasedTriggeringPolicy />
        <OnStartupTriggeringPolicy />
      </Policies>
    </RollingRandomAccessFile>
  </Appenders>
  <Loggers>
    <Root level="info">
      <filters>
        <MarkerFilter marker="NETWORK_PACKETS" onMatch="DENY" onMismatch="NEUTRAL" />${filter}
      </filters>
      <AppenderRef ref="SysOut" />
      <AppenderRef ref="File" />
    </Root>
  </Loggers>
</Configuration>
`;

/** 1.7 to 1.11: this log4j cannot turn lookups off, so a message holding one is dropped. */
const DROP_LOOKUPS = config("%msg", '\n        <RegexFilter regex="(?s).*\\$\\{[^}]*\\}.*" onMatch="DENY" onMismatch="NEUTRAL" />');

/** 1.12 to 1.18: lookups are switched off in the layout. */
const NO_LOOKUPS = config("%msg{nolookups}", "");

/**
 * The JVM arguments that protect [vanilla] (a Mojang version JSON), writing the config into
 * [directory]. Empty for versions whose log4j is already fixed.
 */
function oldLoggingArgs(vanilla, directory) {
  const id = String(vanilla?.logging?.client?.file?.id || "");
  const released = Date.parse(vanilla?.releaseTime || "");
  // 1.18.1, the first release with a fixed log4j, is dated 10 December 2021.
  if (!id || !(released < Date.parse("2021-12-10T00:00:00Z"))) return [];
  const old = id === "client-1.7.xml";
  const file = path.join(directory, old ? "river-log4j-1.7.xml" : "river-log4j-1.12.xml");
  fs.mkdirSync(directory, { recursive: true });
  fs.writeFileSync(file, old ? DROP_LOOKUPS : NO_LOOKUPS);
  return [`-Dlog4j.configurationFile=${file}`];
}

module.exports = { oldLoggingArgs, DROP_LOOKUPS, NO_LOOKUPS };
