# Cambios implementados

## Administración

- Se renombró la clase `Gestor` a `Administrador` y se actualizaron sus referencias.
- Se retiró de Administración la opción de registrar productos.
- Se añadió la edición de un producto seleccionado, conservando la opción de eliminar productos.
- La edición valida los datos del producto y exige que el precio de venta sea mayor que el precio de compra.
- Se incorporaron validaciones para los datos de trabajadores, incluyendo el formato y la longitud de la CI, y un mínimo de tres letras en el nombre.
- Se añadió la edición de datos del empleado seleccionado con las validaciones existentes y una acción para restablecer su contraseña sin mostrar la anterior.
- Las contraseñas se guardan mediante PBKDF2-HMAC-SHA256 con sal aleatoria; las credenciales heredadas en texto plano se migran automáticamente.
- El alta de proveedores muestra errores específicos por campo, exige un nombre con al menos tres letras y un teléfono numérico de 7 a 10 dígitos; la lógica de guardado valida también estos datos y acepta el código generado.
- La asignación, reposición y conciliación del fondo de cambio del cajero se gestionan en un modal con los estilos del proyecto.

## Vendedores y control de caja

- Se registra y muestra el total de ventas de cada vendedor.
- El resumen de ventas y el fondo para vueltos se destaca en la vista del vendedor con alto contraste y formato legible en ambos temas.
- Al confirmar una venta se solicita el monto recibido y se calcula el vuelto.
- El ingreso del monto recibido usa el diálogo visual del proyecto y conserva la validación del pago.
- En “Nueva venta” se muestran como máximo 50 productos por página; los controles permiten recorrer el catálogo y la búsqueda filtra por código, nombre o marca mientras se escribe.
- Al importar órdenes, las líneas repetidas se agrupan por el ID canónico del producto; se rechazan desbordamientos de cantidad y datos de cliente inconsistentes.
- Las órdenes importadas combinan líneas duplicadas por ID de producto, respetan cantidades sin desbordamientos y rechazan datos de cliente inconsistentes dentro de una misma orden.
- Los datos del cliente se validan en tiempo real; se exige nombre y apellido, además de CI y teléfono válidos.
- Cada vendedor tiene un fondo de cambio individual; el vuelto se descuenta de ese fondo y se verifica que haya saldo suficiente.
- Administración puede asignar y reponer fondos, además de retirar y conciliar el saldo.
- Se registra el historial de movimientos de caja y de pagos asociados a las ventas.

## Almacén

- El registro de productos muestra validaciones inmediatas y mensajes específicos para cada campo.
- Se validan nombre, marca, categoría, descripción, precios y stock; se sugieren categorías existentes mientras se escribe y también se acepta una categoría nueva.
- Se exige que el precio de venta supere al precio de compra y que el stock sea un número entero no negativo.
- Al guardar, se muestra el error correspondiente y se enfoca el primer campo inválido.
