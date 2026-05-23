package forex

import cats.effect.{ ConcurrentEffect, Resource, Timer }
import forex.config.ApplicationConfig
import forex.http.clients.OneTimeClient
import forex.http.rates.RatesHttpRoutes
import forex.programs.rates.Program
import forex.services.rates.Interpreters
import org.http4s._
import org.http4s.blaze.client.BlazeClientBuilder
import org.http4s.implicits._
import org.http4s.server.middleware.{ AutoSlash, Timeout }
import org.typelevel.log4cats.Logger
import org.typelevel.log4cats.slf4j.Slf4jLogger

import scala.concurrent.ExecutionContext

object Module {

  def resource[F[_]: ConcurrentEffect: Timer](
      config: ApplicationConfig,
      ec: ExecutionContext
  ): Resource[F, HttpApp[F]] =
    Resource.eval(Slf4jLogger.create[F]).flatMap { implicit logger: Logger[F] =>
      for {
        httpClient <- BlazeClientBuilder[F](ec).resource
        oneFrame   <- Resource.eval(OneTimeClient.make(config.oneFrame, httpClient))
        service = Interpreters.live[F](oneFrame)
        program <- Program.resource[F](service, config.cache.refreshInterval)
      } yield httpApp(config, program)
    }

  private def httpApp[F[_]: ConcurrentEffect: Timer](
      config: ApplicationConfig,
      ratesProgram: forex.programs.RatesProgram[F]
  ): HttpApp[F] = {
    val routes: HttpRoutes[F]                            = new RatesHttpRoutes[F](ratesProgram).routes
    val routesMiddleware: HttpRoutes[F] => HttpRoutes[F] = AutoSlash(_)
    val appMiddleware: HttpApp[F] => HttpApp[F]          = Timeout(config.http.timeout)(_)
    appMiddleware(routesMiddleware(routes).orNotFound)
  }
}
