<?php
/** Loopback-only integration fixture: real tnks_local, all writes rolled back on exit. */
error_reporting(E_ALL & ~E_DEPRECATED);
$backend = $argv[1] ?? '';
$credentials = $argv[2] ?? '';
if (!is_dir($backend) || !$credentials) throw new RuntimeException('Usage: php tools/sos-local-backend.php BACKEND TEMP_CREDENTIAL_FILE');
require $backend.'/vendor/autoload.php';
$app = require $backend.'/bootstrap/app.php';
$kernel = $app->make(Illuminate\Contracts\Http\Kernel::class);
$kernel->bootstrap();
if (config('database.default') !== 'mysql' || config('database.connections.mysql.database') !== 'tnks_local'
    || !in_array(config('database.connections.mysql.host'), ['127.0.0.1', 'localhost'])) {
    throw new RuntimeException('Refusing database other than local MySQL tnks_local');
}
config(['app.debug' => false, 'logging.default' => 'null', 'session.driver' => 'array', 'cache.default' => 'array']);
$before = Illuminate\Support\Facades\DB::table('gk_sos')->count();
$tokensBefore = Illuminate\Support\Facades\DB::table('personal_access_tokens')->count();
Illuminate\Support\Facades\DB::beginTransaction();
register_shutdown_function(function () use ($credentials, $before, $tokensBefore) {
    while (Illuminate\Support\Facades\DB::transactionLevel() > 0) Illuminate\Support\Facades\DB::rollBack();
    if (is_file($credentials)) unlink($credentials);
    $clean = Illuminate\Support\Facades\DB::table('gk_sos')->count() === $before
        && Illuminate\Support\Facades\DB::table('personal_access_tokens')->count() === $tokensBefore;
    echo $clean ? "LOCAL_FIXTURE_ROLLBACK_OK\n" : "LOCAL_FIXTURE_COUNT_CHANGED\n";
});
if (function_exists('pcntl_async_signals')) {
    pcntl_async_signals(true);
    pcntl_signal(SIGTERM, function () { exit(0); });
    pcntl_signal(SIGINT, function () { exit(0); });
}
// Only use an explicitly seeded BBT fixture account, without changing their profile or booking.
$user = App\Models\User::whereHas('biodata', fn ($q) => $q->where('keterangan', 'like', 'SIMULASI BBT UAT TNKS%KETUA'))
    ->whereHas('booking', fn ($q) => $q->where('status_booking', 6))->firstOrFail();
$first = $user->createToken('sos-local-regression-initial');
$second = $user->createToken('sos-local-regression-relogin');
$marker = 'SOS LOCAL REGRESSION '.bin2hex(random_bytes(6));
// No broadcasts, rescue notifications, or external deliveries from this fixture.
Illuminate\Support\Facades\Event::fake([App\Events\SOSTriggered::class]);
$socket = stream_socket_server('tcp://127.0.0.1:18024', $errno, $error);
if (!$socket) throw new RuntimeException('Cannot bind fixture port');
umask(0077);
file_put_contents($credentials, json_encode(['token' => $first->plainTextToken, 'nextToken' => $second->plainTextToken,
    'owner' => 'user:'.$user->id, 'marker' => $marker]));
chmod($credentials, 0600);
echo "LOCAL_FIXTURE_READY tnks_local 127.0.0.1:18024\n";
$deadline = time() + 600;
while (time() < $deadline) {
    $client = @stream_socket_accept($socket, 5);
    if (!$client) continue;
    stream_set_timeout($client, 10);
    $line = trim(fgets($client));
    if (!preg_match('#^(GET|POST) ([^ ]+) HTTP/#', $line, $m)) { fclose($client); continue; }
    [, $method, $path] = $m;
    $headers = [];
    while (($line = fgets($client)) !== false && trim($line) !== '') {
        [$key, $value] = explode(':', $line, 2);
        $headers[strtolower($key)] = trim($value);
    }
    $body = '';
    $remaining = (int) ($headers['content-length'] ?? 0);
    while ($remaining > 0 && !feof($client)) { $chunk = fread($client, $remaining); $body .= $chunk; $remaining -= strlen($chunk); }
    $finish = false;
    if ($path === '/__fixture/revoke') {
        $first->accessToken->delete();
        $status = 200; $content = json_encode(['revoked' => true]);
    } elseif ($path === '/__fixture/state' || $path === '/__fixture/finish') {
        $status = 200; $content = json_encode(['sos' => App\Models\GkSos::where('message', $marker)->count()]);
        $finish = $path === '/__fixture/finish';
    } elseif (in_array($path, ['/api/sos/trigger', '/api/sos/active', '/api/profile/pendaki-identity'])) {
        $app['auth']->forgetGuards();
        $server = ['HTTP_ACCEPT' => 'application/json', 'CONTENT_TYPE' => 'application/json',
            'HTTP_AUTHORIZATION' => $headers['authorization'] ?? '', 'REMOTE_ADDR' => '127.0.0.1'];
        $request = Illuminate\Http\Request::create('http://127.0.0.1:18024'.$path, $method, [], [], [], $server, $body);
        $response = $kernel->handle($request);
        $status = $response->getStatusCode(); $content = $response->getContent();
        $kernel->terminate($request, $response);
    } else { $status = 404; $content = '{}'; }
    fwrite($client, "HTTP/1.1 $status Result\r\nContent-Type: application/json\r\nContent-Length: ".strlen($content)."\r\nConnection: close\r\n\r\n".$content);
    fclose($client);
    if ($finish) break;
}
fclose($socket);
