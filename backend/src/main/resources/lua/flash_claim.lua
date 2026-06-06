local idem = redis.call('GET', KEYS[3])
if idem then
  return {1, idem}
end

local stock = tonumber(redis.call('GET', KEYS[1]) or '-1')
if stock <= 0 then
  return {2, 'SOLD_OUT'}
end

if redis.call('SISMEMBER', KEYS[2], ARGV[1]) == 1 then
  return {3, 'ALREADY_CLAIMED'}
end

redis.call('DECR', KEYS[1])
redis.call('SADD', KEYS[2], ARGV[1])
redis.call('SETEX', KEYS[3], tonumber(ARGV[7]), ARGV[4])
redis.call('ZADD', KEYS[4], tonumber(ARGV[5]), ARGV[6])
return {0, ARGV[4]}
