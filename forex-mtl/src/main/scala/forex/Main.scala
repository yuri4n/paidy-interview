package forex

import cats.effect._
import cats.syntax.all._
import forex.config.Config
import org.http4s.blaze.server.BlazeServerBuilder

import scala.concurrent.ExecutionContext

object Main extends IOApp {

  override def run(args: List[String]): IO[ExitCode] =
    new Application[IO].run(executionContext)
}

class Application[F[_]: ConcurrentEffect: Timer] {

  def run(ec: ExecutionContext): F[ExitCode] =
    Config
      .stream[F]("app")
      .compile
      .lastOrError
      .flatMap { config =>
        Module.resource[F](config, ec).use { httpApp =>
          BlazeServerBuilder[F](ec)
            .bindHttp(config.http.port, config.http.host)
            .withHttpApp(httpApp)
            .serve
            .compile
            .drain
        }
      }
      .as(ExitCode.Success)
}
