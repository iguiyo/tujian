import re, sys

bn = sys.argv[1]
with open(bn, 'r', encoding='utf-8') as f:
    content = f.read()

# 1. 去掉整个 build build.ninja regenerate target 块（多行）
content = re.sub(
    r'(?ms)^build build\.ninja: CUSTOM_COMMAND.*?(?=^build |^rule |^default |^#)',
    '', content)

# 2. 去掉所有带 regenerate-during-build 的行
content = re.sub(r'.*regenerate-during-build.*\n?', '', content)

# 3. 去掉所有 "pool = console" 和 "restat = 1" 行（和 regenerate 一起的）
content = re.sub(r'.*pool = console.*\n?', '', content)
content = re.sub(r'.*restat = 1.*\n?', '', content)

# 4. 把所有 "cmd.exe /C "cd /D X && COMMAND"  换成 "COMMAND"
#    或  "cmd.exe /C "cd /D X && COMMAND && cd /D X" 换成 "COMMAND"
#    难点：COMMAND 内部可能自带双引号！
#    策略：用最保守匹配——找到开头的固定串和结尾的外层引号
#    原始格式：COMMAND = cmd.exe /C "cd /D <PATH> && <CMD>"
#              或 COMMAND = cmd.exe /C "cd /D <PATH> && <CMD> && cd /D <PATH>"
#    两种情况都以 "cmd.exe /C "cd /D " 开头，以行末的引号结尾（但 CMD 里可能有引号）
#    ninja 行里外层引号是行末最后一个非空白引号
lines = content.split('\n')
out = []
for line in lines:
    stripped = line.rstrip()
    m = re.match(r'(\s*COMMAND = )cm\w+\.exe /C "cd /D [^"]+ && (.*)', stripped)
    if m:
        prefix = m.group(1)
        rest = m.group(2)
        # rest 现在是：真实命令体  && cd /D PATH"   或者直接就是 真实命令体"
        # 找 && cd /D ..." 结尾（第二种格式）
        tail = re.match(r'(.+?)\s*&& cd /D [^"]*"\s*$', rest)
        if tail:
            out.append(prefix + tail.group(1).rstrip())
        else:
            # 第一种格式：去掉最后的外层引号
            out.append(prefix + rest.rstrip().rstrip('"').rstrip())
    else:
        out.append(line)

# 5. 清理多余空行
final = []
blank = 0
for l in out:
    if l.strip() == '':
        if blank < 1:
            final.append(l)
        blank += 1
    else:
        final.append(l)
        blank = 0

with open(bn, 'w', encoding='utf-8', newline='\n') as f:
    f.write('\n'.join(final))

print('done')
