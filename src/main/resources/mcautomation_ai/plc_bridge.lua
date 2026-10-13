-- plc_bridge: relays any ComputerCraft peripheral to an NX Studio cabinet (Minecraft Automation).
-- Put a computer against a cabinet section (or reach one through a wired modem network that also reaches the machines),
-- save this file as "startup.lua" (or run it: plc_bridge). In NX Studio, page "ComputerCraft peripherals", click a method
-- to bind it to a tag. IN bindings read the method every second into the tag, OUT bindings call the method when the tag changes.
local plc = peripheral.find("nx_plc")
if not plc then
  error("no nx_plc peripheral: put the computer against a cabinet section, or use a wired modem")
end

local PUBLISH_EVERY = 5   -- seconds between two reports of the visible peripherals
local last = {}           -- last value sent through each OUT binding
local tick = 0

local function publish()
  local list = {}
  for _, name in ipairs(peripheral.getNames()) do
    local t = peripheral.getType(name)
    if t ~= "nx_plc" then
      list[#list + 1] = { name = name, type = t or "?", methods = peripheral.getMethods(name) or {} }
    end
  end
  plc.publishPeripherals(list)
end

local function scalar(v)
  if type(v) == "number" or type(v) == "boolean" then return v end
  if type(v) == "table" then   -- a table: the first number inside (energy stored, amount...)
    for _, x in pairs(v) do
      if type(x) == "number" then return x end
    end
  end
  return nil
end

term.clear(); term.setCursorPos(1, 1)
print("plc_bridge: " .. peripheral.getName(plc))
while true do
  if tick % PUBLISH_EVERY == 0 then publish() end
  tick = tick + 1
  for i, b in ipairs(plc.getBindings()) do
    if b.dir == "in" then
      local ok, v = pcall(peripheral.call, b.peripheral, b.method)
      v = ok and scalar(v) or nil
      if v ~= nil then pcall(plc.writeTag, b.tag, v) end
    else
      local ok, v = pcall(plc.readTag, b.tag)
      if ok and last[i] ~= v then
        local done = pcall(peripheral.call, b.peripheral, b.method, v)
        if done then last[i] = v end
      end
    end
  end
  sleep(1)
end
