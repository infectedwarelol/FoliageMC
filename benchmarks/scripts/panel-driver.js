'use strict'

const net = require('net')
const fs = require('fs')
const path = require('path')
const { spawn } = require('child_process')

const host = process.env.RCON_HOST || '127.0.0.1'
const rconPort = Number(process.env.RCON_PORT || 25575)
const password = process.env.RCON_PASSWORD || ''
const gamePort = Number(process.env.GAME_PORT || 25565)
const build = process.env.BUILD_LABEL || 'unknown'
const repetitions = Number(process.env.REPETITIONS || 3)
const measureSeconds = Number(process.env.MEASURE_SECONDS || 90)
const resultsFile = process.env.RESULTS_FILE || 'results.jsonl'
const botScript = path.join(__dirname, '..', 'bot', 'bot.js')
const entityType = process.env.ENTITY_TYPE || 'minecraft:cow'
const mixedEntities = Number(process.env.MIXED_ENTITIES || 1500)
const teleportIntervalMs = Number(process.env.TELEPORT_INTERVAL_MS || 0)
const teleportRange = Number(process.env.TELEPORT_RANGE || 10000)
const packetsFile = process.env.BOT_PACKETS || 'packets.json'

const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms))

class Rcon {
  constructor () {
    this.nextId = 1
    this.pending = new Map()
    this.buffer = Buffer.alloc(0)
  }

  connect () {
    return new Promise((resolve, reject) => {
      this.socket = net.connect(rconPort, host, () => resolve())
      this.socket.on('error', reject)
      this.socket.on('data', (chunk) => this.onData(chunk))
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

  request (type, body) {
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
      }, 30000)
      this.pending.set(id, (response) => {
        clearTimeout(timer)
        resolve(response)
      })
      this.socket.write(packet)
    })
  }

  async login () {
    const response = await this.request(3, password)
    return response
  }

  command (text) {
    return this.request(2, text)
  }
}

const stripColors = (text) => text.replace(/§./g, '')

async function connectRcon () {
  for (let attempt = 0; attempt < 600; attempt++) {
    try {
      const rcon = new Rcon()
      await rcon.connect()
      await rcon.login()
      return rcon
    } catch (error) {
      await sleep(2000)
    }
  }
  throw new Error('rcon never came up')
}

async function announce (rcon, text) {
  console.log(new Date().toISOString() + ' ' + text)
  await rcon.command('say [bench] ' + text)
}

async function buildPen (rcon, centerX) {
  await rcon.command(`forceload add ${centerX - 32} -32 ${centerX + 32} 32`)
  await sleep(5000)
  await rcon.command(`fill ${centerX - 20} 120 -20 ${centerX + 20} 120 20 minecraft:stone`)
  await rcon.command(`fill ${centerX - 21} 121 -21 ${centerX + 21} 124 21 minecraft:glass hollow`)
  await rcon.command(`fill ${centerX - 20} 121 -20 ${centerX + 20} 124 20 minecraft:air`)
}

async function summonCows (rcon, centerX, total) {
  const side = Math.ceil(Math.sqrt(total))
  let spawned = 0
  for (let i = 0; i < side && spawned < total; i++) {
    for (let j = 0; j < side && spawned < total; j++) {
      const x = (centerX - 19 + (i * 38) / side).toFixed(2)
      const z = (-19 + (j * 38) / side).toFixed(2)
      await rcon.command(`summon ${entityType} ${x} 121 ${z} {PersistenceRequired:1b}`)
      spawned++
    }
  }
}

function runBots (count, seconds) {
  return new Promise((resolve) => {
    const child = spawn(process.execPath, [botScript], {
      env: { ...process.env, BOT_PACKETS: packetsFile, BOT_PORT: String(gamePort), BOT_COUNT: String(count), BOT_RADIUS: '15', BOT_DURATION: String(seconds) },
      stdio: ['ignore', 'pipe', 'inherit']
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
  })
}

function parseTps (text) {
  const clean = stripColors(text)
  const util = clean.match(/Utilisation:\s*([\d.]+)%\s*\/\s*([\d.]+)%/)
  const regions = [...clean.matchAll(/([\d.]+)% util at ([\d.]+) MSPT at ([\d.]+) TPS/g)].map((match) => ({
    utilisation: Number(match[1]),
    mspt: Number(match[2]),
    tps: Number(match[3])
  }))
  return {
    totalUtilisation: util ? Number(util[1]) : null,
    utilisationCapacity: util ? Number(util[2]) : null,
    regions,
    maxRegionMspt: regions.length ? Math.max(...regions.map((region) => region.mspt)) : null,
    raw: clean
  }
}

async function cleanup (rcon) {
  await rcon.command(`kill @e[type=${entityType}]`)
  await rcon.command('forceload remove all')
  await sleep(10000)
}

async function scenario (rcon, name, count, repetition) {
  await announce(rcon, `${build} ${name} ${count} run ${repetition}/${repetitions}: setting up`)
  await buildPen(rcon, 0)
  let bots = null
  if (name === 'entities') {
    await summonCows(rcon, 0, count)
  } else if (name === 'mixed') {
    await summonCows(rcon, 0, mixedEntities)
  } else if (name === 'split') {
    await buildPen(rcon, 4000)
    await summonCows(rcon, 0, Math.floor(count / 2))
    await summonCows(rcon, 4000, count - Math.floor(count / 2))
  }
  const isBotScenario = name === 'players' || name === 'mixed'
  const rampSeconds = isBotScenario ? Math.ceil(count * 0.2) : 0
  const botsDone = isBotScenario ? runBots(count, rampSeconds + measureSeconds + 30) : null
  await announce(rcon, `${build} ${name} run ${repetition}: load running, measuring ${measureSeconds}s`)
  let teleporting = isBotScenario && teleportIntervalMs > 0
  const teleports = (async () => {
    let issued = 0
    await sleep(rampSeconds * 1000)
    while (teleporting) {
      const target = Math.floor(Math.random() * count)
      const x = Math.floor((Math.random() * 2 - 1) * teleportRange)
      const z = Math.floor((Math.random() * 2 - 1) * teleportRange)
      await rcon.command(`tp bot${target} ${x} 120 ${z}`).catch(() => null)
      issued++
      await sleep(teleportIntervalMs)
    }
    return issued
  })()
  await sleep(20000 + rampSeconds * 1000)
  await sleep(measureSeconds * 1000)
  const tps = parseTps(await rcon.command('tps'))
  teleporting = false
  const teleportsIssued = await teleports
  if (botsDone) bots = await botsDone
  const result = { build, scenario: name, entityType, count, teleportsIssued, repetition, measureSeconds, time: new Date().toISOString(), tps, bots }
  fs.appendFileSync(resultsFile, JSON.stringify(result) + '\n')
  await announce(rcon, `${build} ${name} run ${repetition}: busiest region ${tps.maxRegionMspt} MSPT, total util ${tps.totalUtilisation}%/${tps.utilisationCapacity}%, regions ${tps.regions.length}` +
    (bots ? `, bots ${bots.playingAtEnd}/${bots.requested} playing, ${bots.chats} chats, ${bots.commands} commands, ${teleportsIssued} teleports` : ''))
  await cleanup(rcon)
}

async function main () {
  const rcon = await connectRcon()
  await sleep(15000)
  await announce(rcon, `benchmark suite starting on ${build}`)
  await rcon.command('gamerule mob_griefing false')
  await rcon.command('gamerule max_entity_cramming 0')
  await rcon.command('setworldspawn 0 121 0')
  const plan = (process.env.SCENARIOS || 'players:100,entities:1500,split:3000').split(',').map((entry) => {
    const [name, count] = entry.split(':')
    return { name, count: Number(count) }
  })
  for (let repetition = 1; repetition <= repetitions; repetition++) {
    for (const step of plan) {
      await scenario(rcon, step.name, step.count, repetition)
    }
  }
  await announce(rcon, `benchmark suite finished on ${build}`)
  rcon.socket.end()
}

main().catch((error) => {
  console.error(error)
  process.exit(1)
})
