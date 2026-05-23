package forex.programs.rates

import cats.effect.concurrent.Ref
import cats.effect.syntax.concurrent._
import cats.effect.{ Concurrent, Resource, Timer }
import cats.syntax.all._
import forex.domain.Rate
import forex.services.RatesService
import fs2.Stream
import org.typelevel.log4cats.Logger

import scala.concurrent.duration.FiniteDuration

import errors._

final class Program[F[_]: Concurrent] private (
    cache: Ref[F, Map[Rate.Pair, Rate]]
) extends Algebra[F] {

  override def get(request: Protocol.GetRatesRequest): F[Error Either Rate] = {
    val pair = Rate.Pair(request.from, request.to)
    cache.get.map(_.get(pair).toRight(Error.RateNotAvailable(pair)))
  }
}

object Program {

  def resource[F[_]: Concurrent: Timer: Logger](
      service: RatesService[F],
      refreshInterval: FiniteDuration
  ): Resource[F, Algebra[F]] =
    for {
      cache <- Resource.eval(Ref.of[F, Map[Rate.Pair, Rate]](Map.empty))
      _     <- refreshStream(service, cache, refreshInterval).compile.drain.background
    } yield new Program[F](cache)

  private def refreshStream[F[_]: Concurrent: Timer: Logger](
      service: RatesService[F],
      cache: Ref[F, Map[Rate.Pair, Rate]],
      interval: FiniteDuration
  ): Stream[F, Unit] =
    Stream.eval(refreshOnce(service, cache)) ++
      Stream.fixedRate[F](interval).evalMap(_ => refreshOnce(service, cache))

  private def refreshOnce[F[_]: Concurrent: Logger](
      service: RatesService[F],
      cache: Ref[F, Map[Rate.Pair, Rate]]
  ): F[Unit] =
    service.getAll.flatMap {
      case Right(rates) => cache.set(rates.map(r => r.pair -> r).toMap)
      case Left(err)    => Logger[F].warn(s"rates refresh failed; keeping stale cache: $err")
    }
}
