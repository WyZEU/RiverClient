function address(server) {
  return String(server.ip || "").trim().toLowerCase().replace(/:25565$/, "").replace(/\.$/, "");
}

export function serverRows(pinned, live, recent) {
  const addresses = new Set(pinned.map(address));
  const servers = pinned.map((server) => {
    const status = live.find((item) => address(item) === address(server));
    return { statusKnown: false, ...status, ...server, partner: true };
  });
  for (const server of recent) {
    if (!addresses.has(address(server))) servers.push(server);
  }

  // A confirmed outage disables Join without moving the partner under Offline.
  const folded = (s) => !s.partner && s.statusKnown !== false && !s.online;
  return {
    servers,
    reachableServers: servers.filter((s) => !folded(s)),
    offlineServers: servers.filter(folded)
  };
}
