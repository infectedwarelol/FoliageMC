'use strict'

const net = require('net')
const fs = require('fs')
const path = require('path')
const { spawn } = require('child_process')

const rconHost = process.env.RCON_HOST || '127.0.0.1'
const rconPort = Number(process.env.RCON_PORT || 25575)
const rconPassword = process.env.RCON_PASSWORD || ''
const gamePort = Number(process.env.GAME_PORT || 25565)
const packetsFile = process.env.BOT_PACKETS || 'packets.json'
const resultsFile = process.env.RESULTS_FILE || 'campaign.jsonl'
const spec = JSON.parse(process.env.SCENARIO || '{}')
const botScript = path.join(__dirname, '..', 'bot', 'bot.js')

const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms))
const randomInt = (bound) => Math.floor(Math.random() * bound)
const stripColors = (text) => text.replace(/§./g, '')

class Rcon {
  constructor () {
    this.nextId = 1
    this.pending = new Map()
    this.buffer = Buffer.alloc(0)
    this.queue = Promise.resolve()
  }

  connect () {
    return new Promise((resolve, reject) => {
      this.socket = net.connect(rconPort, rconHost, resolve)
      this.socket.once('error', reject)
      this.socket.on('data', (chunk) => this.onData(chunk))
      this.socket.on('close', () => {
        if (this.ready) {
          console.error('rcon closed: server went down')
          process.exit(3)
        }
      })
    })
  }

  onData (chunk) {
    this.buffer = Buffer.concat([this.buffer, chunk])
    while (this.buffer.length >= 4) {
      const length = this.buffer.readInt32LE(0)
      if (this.buffer.length < length + 4) return
      const id = this.buffer.readInt32LE(4)
      const body = this.buffer.toString('utf8', 12, length + 2)
      this.buffer = this.buffer.subarray(length + 4)
      const waiter = this.pending.get(id)
      if (waiter) {
        this.pending.delete(id)
        waiter(body)
      }
    }
  }

  raw (type, body) {
    const id = this.nextId++
    const payload = Buffer.from(body, 'utf8')
    const packet = Buffer.alloc(14 + payload.length)
    packet.writeInt32LE(10 + payload.length, 0)
    packet.writeInt32LE(id, 4)
    packet.writeInt32LE(type, 8)
    payload.copy(packet, 12)
    return new Promise((resolve, reject) => {
      const timer = setTimeout(() => {
        this.pending.delete(id)
        reject(new Error('rcon timeout: ' + body))
      }, 60000)
      this.pending.set(id, (response) => {
        clearTimeout(timer)
        resolve(response)
      })
      this.socket.write(packet)
    })
  }

  command (text) {
    const result = this.queue.then(() => this.raw(2, text))
    this.queue = result.catch(() => null)
    return result
  }
}

async function connectRcon () {
  for (let attempt = 0; attempt < 300; attempt++) {
    try {
      const rcon = new Rcon()
      await rcon.connect()
      await rcon.raw(3, rconPassword)
      rcon.ready = true
      return rcon
    } catch (error) {
      await sleep(2000)
    }
  }
  throw new Error('rcon unavailable')
}

function parseTps (text) {
  const clean = stripColors(text)
  const util = clean.match(/Utilisation:\s*([\d.,]+)%\s*\/\s*([\d.,]+)%/)
  const regionCount = clean.match(/(\d+) regions?,/)
  const tpsRange = clean.match(/Min\/Median\/Max TPS:\s*([\d.]+)\/([\d.]+)\/([\d.]+)/)
  const regions = [...clean.matchAll(/([\d.]+)% util at ([\d.,]+) MSPT at ([\d.]+) TPS[\s\S]*?Chunks: ([\d,]+) Players: ([\d,]+) Entities: ([\d,]+)/g)].map((match) => ({
    utilisation: Number(match[1]),
    mspt: Number(match[2].replace(/,/g, '')),
    tps: Number(match[3]),
    chunks: Number(match[4].replace(/,/g, '')),
    players: Number(match[5].replace(/,/g, '')),
    entities: Number(match[6].replace(/,/g, ''))
  }))
  return {
    utilisation: util ? Number(util[1].replace(/,/g, '')) : null,
    capacity: util ? Number(util[2].replace(/,/g, '')) : null,
    regionCount: regionCount ? Number(regionCount[1]) : null,
    minTps: tpsRange ? Number(tpsRange[1]) : null,
    medianTps: tpsRange ? Number(tpsRange[2]) : null,
    maxRegionMspt: regions.length ? Math.max(...regions.map((region) => region.mspt)) : null,
    busiest: regions[0] || null
  }
}

function runBots () {
  const ramp = spec.bots * (spec.joinMs || 200) / 1000
  return new Promise((resolve) => {
    const child = spawn(process.execPath, [botScript], {
      env: {
        ...process.env,
        BOT_PACKETS: packetsFile,
        BOT_PORT: String(gamePort),
        BOT_COUNT: String(spec.bots),
        BOT_RADIUS: String(spec.radius || 15),
        BOT_DURATION: String(Math.ceil(spec.measure + 40)),
        BOT_JOIN_INTERVAL_MS: String(spec.joinMs || 200),
        BOT_CHAT_INTERVAL_MS: String(spec.chatMs || 0),
        BOT_COMMAND_INTERVAL_MS: String(spec.cmdMs || 0),
        BOT_SESSION_SECONDS: String(spec.session || 0),
        ...(spec.botCommands ? { BOT_COMMANDS: spec.botCommands.join('|') } : {})
      },
      stdio: ['ignore', 'pipe', 'ignore']
    })
    let output = ''
    child.stdout.on('data', (chunk) => { output += chunk })
    child.on('exit', () => {
      try {
        resolve(JSON.parse(output))
      } catch (error) {
        resolve({ error: 'bot output unreadable' })
      }
    })
  }).then((stats) => ({ ...stats, rampSeconds: ramp }))
}

function clusterCenters (count, range) {
  const centers = []
  for (let index = 0; index < count; index++) {
    const angle = (index / count) * Math.PI * 2
    centers.push({ x: Math.round(Math.cos(angle) * range), z: Math.round(Math.sin(angle) * range) })
  }
  return centers
}

function teleportTarget (tp, centers) {
  if (tp.mode === 'cluster') {
    const center = centers[randomInt(centers.length)]
    return { x: center.x + randomInt(129) - 64, z: center.z + randomInt(129) - 64 }
  }
  if (tp.mode === 'explore') {
    const angle = Math.random() * Math.PI * 2
    const distance = tp.range + Math.random() * tp.range
    return { x: Math.round(Math.cos(angle) * distance), z: Math.round(Math.sin(angle) * distance) }
  }
  return { x: randomInt(tp.range * 2 + 1) - tp.range, z: randomInt(tp.range * 2 + 1) - tp.range }
}

const actionCommands = {
  blocks: (bot, tick) => [`execute at ${bot} run setblock ~1 ~ ~1 ${tick % 2 === 0 ? 'minecraft:cobblestone' : 'minecraft:air'}`],
  inventory: (bot, tick) => tick % 3 === 0
    ? [`give ${bot} minecraft:oak_log 32`, `item replace entity ${bot} armor.head with minecraft:iron_helmet`]
    : [`clear ${bot} minecraft:oak_log 16`],
  death: (bot) => [`kill ${bot}`],
  fight: (bot) => [`execute at ${bot} run summon minecraft:zombie ~3 ~ ~3`],
  spawn: (bot) => [`execute at ${bot} run summon minecraft:pig ~2 ~ ~`],
  pvp: (bot, tick, other) => [`damage ${bot} 1 minecraft:player_attack by ${other}`],
  plugin: (bot, tick) => [tick % 2 === 0 ? `tab parse ${bot} %player%` : 'chunky progress'],
  commands: () => ['time query daytime', 'list', 'weather query']
}

async function actionLoop (rcon, state) {
  const actions = spec.actions || []
  if (actions.length === 0 || !spec.actionMs) return 0
  let issued = 0
  let tick = 0
  while (state.running) {
    const action = actions[tick % actions.length]
    const bot = 'bot' + randomInt(spec.bots)
    const other = 'bot' + randomInt(spec.bots)
    for (const command of actionCommands[action](bot, tick, other)) {
      rcon.command(command).catch(() => null)
      issued++
    }
    tick++
    await sleep(spec.actionMs)
  }
  return issued
}

async function teleportLoop (rcon, state) {
  const tp = spec.tp
  if (!tp || !tp.intervalMs) return 0
  const centers = clusterCenters(tp.clusters || 5, tp.range || 2000)
  let issued = 0
  while (state.running) {
    const target = teleportTarget(tp, centers)
    rcon.command(`tp bot${randomInt(spec.bots)} ${target.x} 120 ${target.z}`).catch(() => null)
    issued++
    await sleep(tp.intervalMs)
  }
  return issued
}

async function spawnEntities (rcon) {
  const entities = spec.entities
  if (!entities || !entities.count) return
  await rcon.command('forceload add -32 -32 32 32')
  await rcon.command('fill -20 120 -20 20 120 20 minecraft:stone')
  await rcon.command('fill -21 121 -21 21 124 21 minecraft:glass hollow')
  await rcon.command('fill -20 121 -20 20 124 20 minecraft:air')
  const side = Math.ceil(Math.sqrt(entities.count))
  let spawned = 0
  for (let i = 0; i < side && spawned < entities.count; i++) {
    for (let j = 0; j < side && spawned < entities.count; j++) {
      await rcon.command(`summon ${entities.type} ${(-19 + i * 38 / side).toFixed(2)} 121 ${(-19 + j * 38 / side).toFixed(2)} {PersistenceRequired:1b}`)
      spawned++
    }
  }
}

async function main () {
  const rcon = await connectRcon()
  const say = (text) => rcon.command('say [bench] ' + text).catch(() => null)
  await rcon.command('kill @e[type=!minecraft:player]')
  await rcon.command('forceload remove all')
  await rcon.command('setworldspawn 0 121 0')
  await say(`#${spec.id} ${spec.name}: ${spec.bots} bots, measuring ${spec.measure}s`)
  await spawnEntities(rcon)
  const state = { running: true }
  const botsDone = spec.bots > 0 ? runBots() : Promise.resolve(null)
  const ramp = spec.bots * (spec.joinMs || 200)
  await sleep(ramp + 15000)
  if (spec.tp && spec.tp.spreadAtStart) {
    const centers = clusterCenters(spec.tp.clusters || 5, spec.tp.range || 2000)
    for (let index = 0; index < spec.bots; index++) {
      const center = centers[index % centers.length]
      await rcon.command(`tp bot${index} ${center.x + randomInt(65) - 32} 120 ${center.z + randomInt(65) - 32}`).catch(() => null)
    }
    await sleep(20000)
  }
  const loops = Promise.all([actionLoop(rcon, state), teleportLoop(rcon, state)])
  const samples = []
  const started = Date.now()
  while (Date.now() - started < spec.measure * 1000) {
    await sleep(Math.min(15000, spec.measure * 1000))
    const begin = Date.now()
    const text = await rcon.command('tps').catch(() => '')
    samples.push({ at: Math.round((Date.now() - started) / 1000), rconLatencyMs: Date.now() - begin, ...parseTps(text) })
  }
  state.running = false
  const [actionsIssued, teleportsIssued] = await loops
  const bots = await botsDone
  const mspts = samples.map((sample) => sample.maxRegionMspt).filter((value) => value !== null)
  const result = {
    id: spec.id,
    name: spec.name,
    spec,
    time: new Date().toISOString(),
    samples,
    summary: {
      worstRegionMsptMax: mspts.length ? Math.max(...mspts) : null,
      worstRegionMsptMean: mspts.length ? mspts.reduce((a, b) => a + b, 0) / mspts.length : null,
      minTps: Math.min(...samples.map((sample) => sample.minTps ?? 20)),
      maxRegions: Math.max(...samples.map((sample) => sample.regionCount ?? 0)),
      actionsIssued,
      teleportsIssued
    },
    bots
  }
  fs.appendFileSync(resultsFile, JSON.stringify(result) + '\n')
  await say(`#${spec.id} done: worst region ${result.summary.worstRegionMsptMax} MSPT max, min TPS ${result.summary.minTps}` + (bots ? `, bots ${bots.playingAtEnd}/${spec.bots}` : ''))
  await rcon.command('kill @e[type=!minecraft:player]').catch(() => null)
  await rcon.command('forceload remove all').catch(() => null)
  rcon.ready = false
  rcon.socket.end()
}

main().catch((error) => {
  console.error(error)
  process.exit(1)
})
