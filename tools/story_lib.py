"""Helpers that build the story JSON used by the Untraceable SMP story director."""


def arc(title_, region, steps):
    return {"title": title_, "region": region, "steps": [s for s in steps if s is not None]}


def _where(step, at=None, place=None, offset=None, region=None):
    if at == "hero":
        step["at"] = "hero"
    elif at is not None:
        step["at"] = at
    if place:
        step["place"] = place
    if offset:
        step["offset"] = offset
    if region:
        step["region"] = region
    return step


def title(text, sub):
    return {"type": "title", "text": text, "sub": sub, "pause": 80}


def server(text):
    return {"type": "chat", "text": text, "pause": 50}


def say(who, text, if_=None):
    s = {"type": "chat", "speaker": who, "text": text, "pause": 60}
    if if_:
        s["if"] = if_
    return s


def msg(text):
    return {"type": "do", "do": ["msg:" + text]}


def do(*ops):
    return {"type": "do", "do": list(ops)}


def wait(ticks):
    return {"type": "wait", "ticks": ticks}


def label(name):
    return {"type": "label", "name": name}


def goto(name):
    return {"type": "goto", "label": name}


def if_(cond, then, else_=None):
    s = {"type": "if", "cond": cond, "then": then}
    if else_:
        s["else"] = else_
    return s


def choice(text, ops=None, goto=None, if_=None):
    c = {"text": text, "do": ops or []}
    if goto:
        c["goto"] = goto
    if if_:
        c["if"] = if_
    return c


def dialogue(who, lines, choices=None, ops=None, if_=None):
    s = {"type": "dialogue", "speaker": who, "lines": lines, "choices": choices or []}
    if ops:
        s["do"] = ops
    if if_:
        s["if"] = if_
    return s


def build(structure, name, at=None, place=None, offset=None, region=None, size=10, style="spawn", items=None):
    s = {"type": "build", "structure": structure, "name": name, "size": size, "style": style}
    if items:
        s["items"] = items
    return _where(s, at, place, offset, region)


def secret(name, structure, at=None, place=None, offset=None, region=None, size=4, style="spawn", items=None, do=None):
    s = {"type": "secret", "name": name, "structure": structure, "size": size, "style": style,
         "items": items or [], "do": do or []}
    return _where(s, at, place, offset, region)


def reach(hint, at=None, place=None, offset=None, region=None, radius=6, height=8):
    s = {"type": "reach", "hint": hint, "radius": radius, "height": height}
    return _where(s, at, place, offset, region)


def collect(hint, item, count, take=False):
    return {"type": "collect", "hint": hint, "item": item, "count": count, "take": take}


def enemy(who, tier="elite", kit="sword", count=1, yields=False, if_=None):
    e = {"char": who, "tier": tier, "kit": kit, "count": count, "yield": yields}
    if if_:
        e["if"] = if_
    return e


def ally(who, tier="elite", kit="sword", if_=None):
    a = {"char": who, "tier": tier, "kit": kit}
    if if_:
        a["if"] = if_
    return a


def fight(enemies, at=None, place=None, offset=None, region=None, allies=None, hint="", win=None, if_=None):
    s = {"type": "fight", "enemies": enemies, "allies": allies or [], "hint": hint, "win": win or []}
    if if_:
        s["if"] = if_
    return _where(s, at, place, offset, region)


def npc(who, at=None, place=None, offset=None, kit="sword", region=None):
    s = {"type": "npc", "char": who, "kit": kit}
    return _where(s, at, place, offset, region)


def rescue(place, limit, seconds, targets):
    return {"type": "rescue", "place": place, "limit": limit, "seconds": seconds, "targets": targets}


def destroy(hint):
    return {"type": "destroy", "hint": hint}


def ending(id_):
    return {"type": "ending", "id": id_}


def ending_select(who, lines):
    return {"type": "ending_select", "speaker": who, "lines": lines}


def await_build(region, teleport=False):
    return {"type": "await_build", "region": region, "teleport": teleport}


def chapter(name):
    return {"type": "title", "text": "", "sub": name, "pause": 60}


def clues(intro, npcs, hint="Question the witnesses (right-click the glowing people)", at=None, place=None, offset=None, region=None, ops=None):
    s = {"type": "clues", "intro": intro, "hint": hint, "npcs": [
        dict({"char": n[0], "at": [n[1][0], 0, n[1][1]], "lines": n[2]}, **({"if": n[3]} if len(n) > 3 else {})) for n in npcs]}
    if ops:
        s["do"] = ops
    return _where(s, at, place, offset, region)


def gear(tier, hint, pieces=4):
    return {"type": "gear", "tier": tier, "pieces": pieces, "hint": hint}


def soldier(who, tier="grunt", kit="sword", weight=1, if_=None):
    e = {"char": who, "tier": tier, "kit": kit, "weight": weight}
    if if_:
        e["if"] = if_
    return e


def battle(name, mode, army, total=30, max_alive=8, seconds=120, radius=6, commander=None, allies=None, hint="",
           win=None, at=None, place=None, offset=None, region=None, per_wave=3, ring=20):
    s = {"type": "battle", "name": name, "mode": mode, "army": army, "total": total, "maxAlive": max_alive,
         "seconds": seconds, "radius": radius, "allies": allies or [], "hint": hint, "win": win or [],
         "perWave": per_wave, "ring": ring}
    if commander:
        s["commander"] = commander
    return _where(s, at, place, offset, region)
