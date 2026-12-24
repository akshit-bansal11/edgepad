# Edgepad relay

A small server of your own that lets your phone reach your laptop when they are not on the same network.
It joins the two connections and passes the bytes along. It does not have your pairing key, so it cannot read them.

The relay is only the middle part. The Edgepad apps need a version with remote access to use it.

## What you need

- A Linux computer that is always on and can be reached from the internet, such as a rented virtual server.
- A domain name you control. The steps use `relay.example.com`; put your own name everywhere you see it.
- Ports 80 and 443 free on that computer and open in its firewall.
- [Docker](https://docs.docker.com/engine/install/) with its Compose plugin, and Git.

## Set it up

1. Where you manage your domain, add an `A` record for `relay.example.com` with your server's IPv4 address.
   Do not add an `AAAA` (IPv6) record.
2. Sign in to the server and get the code:

   ```sh
   git clone https://github.com/akshit-bansal11/edgepad.git
   cd edgepad/relay
   ```

3. Make the file `edgepad/relay/.env` with your domain name in it:

   ```sh
   echo "RELAY_DOMAIN=relay.example.com" > .env
   ```

4. Start it:

   ```sh
   sudo docker compose up -d --build
   ```

5. In a browser, open `https://relay.example.com/healthz`. You should see an empty page with no certificate
   warning. If you see an error, wait a minute and try again, then run `sudo docker compose logs` in
   `edgepad/relay` and read what it says.

6. On the laptop, open Edgepad's **Remote access** setting and enter `https://relay.example.com`.

The relay starts again by itself when the server restarts.

## Update it

In `edgepad/relay`:

```sh
git pull
sudo docker compose build --pull
sudo docker compose pull caddy
sudo docker compose up -d --force-recreate
```

## Turn it off

1. On the laptop, open **Remote access** and empty the field.
2. In `edgepad/relay` on the server:

   ```sh
   sudo docker compose down
   ```

To remove the certificate as well, use `sudo docker compose down --volumes` instead.

## What it keeps and what it limits

It has no database and no accounts, and it does not log ids, tokens or client addresses. Whoever runs it can
still see, with other tools on the server, which addresses connect to it and how much they send.

- A connection waiting for its partner is dropped after 5 minutes.
- A joined pair with nothing passing for 2 minutes is closed.
- One address may hold 32 connections and make 60 requests a minute.
- At most 1000 connections may wait and 2000 pairs may be joined at once.
